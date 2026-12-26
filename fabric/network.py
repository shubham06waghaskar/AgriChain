#!/usr/bin/env python3
"""One-host Fabric lab. Run from a Linux shell or GitHub Codespaces, no Docker daemon."""
import hashlib, io, json, os, re, shutil, signal, socket, subprocess as sp, sys, tarfile, time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORK = Path(os.environ.get('AGRI_LAB', ROOT/'.fabric')).resolve()
DIST = Path(os.environ.get('FABRIC_DIST', WORK/'dist')).resolve()
N = WORK/'network'
ORG = [('Farm','farm',7051),('Transit','transit',8051),('Retail','retail',9051)]
ORDER = '127.0.0.1:7050'
CH = 'supply'
proc = []
COMPACT = '--compact' in sys.argv
PUBLIC_WEB = '--public-web' in sys.argv
if COMPACT:
    # Limits apply separately to each native process. Peer state stays separate.
    os.environ.update(GOGC='45', GOMEMLIMIT='32MiB', MALLOC_ARENA_MAX='2')

def jvm(web):
    if not COMPACT:
        return ['java','-XX:ActiveProcessorCount=2','-Xmx384m' if web else '-Xmx128m']
    flags = ['java','-XX:ActiveProcessorCount=1','-XX:+UseSerialGC','-XX:TieredStopAtLevel=1',
             '-Xss384k','-Xms16m','-XX:ReservedCodeCacheSize=32m','-XX:MinHeapFreeRatio=10',
             '-XX:MaxHeapFreeRatio=25','-Xmx84m' if web else '-Xmx40m',
             '-Dio.grpc.netty.shaded.io.netty.allocator.numDirectArenas=1',
             '-Dio.grpc.netty.shaded.io.netty.noPreferDirect=true']
    if web:
        flags += ['-Dserver.tomcat.threads.max=8','-Dserver.tomcat.threads.min-spare=2',
                  '-Dspring.datasource.hikari.maximum-pool-size=5',
                  '-Dspring.datasource.hikari.minimum-idle=1']
    return flags
os.umask(0o077)
os.environ.update(PATH=str(DIST/'bin')+':'+os.environ['PATH'],FABRIC_CFG_PATH=str(N),
                  FABRIC_LOGGING_SPEC='WARN',GOMAXPROCS='2',NO_PROXY='127.0.0.1,localhost',no_proxy='127.0.0.1,localhost')
ca = N/'ordererOrganizations/lab.test/orderers/orderer.lab.test/tls'

def run(*args, env=None, quiet=False):
    line=list(map(str,args))
    p=sp.run(line, cwd=N, env=env, text=True, stdout=sp.PIPE, stderr=sp.PIPE,timeout=90)
    if p.returncode:
        if not quiet: print(p.stdout,p.stderr,file=sys.stderr)
        raise RuntimeError(' '.join(line[:5])+' failed: '+p.stderr[-600:])
    return p.stdout.strip()

def start(name, cmd, env=None):
    log=WORK/(name+'.log')
    with log.open('w') as out:
        p=sp.Popen(cmd,cwd=N,env=env,stdout=out,stderr=sp.STDOUT,start_new_session=True)
    proc.append((p,log))
    return p

def check():
    for p,log in proc:
        if p.poll() is not None:
            lines=log.read_text().splitlines()
            cause=next((line for line in lines if 'panic:' in line), '')
            raise RuntimeError(str(log)+' stopped\n'+cause[:500]+'\n'+'\n'.join(lines[-16:])[-2000:])

def wait(port):
    for i in range(675 if COMPACT else 225):
        check()
        try:
            with socket.create_connection(('127.0.0.1',port),.4): return
        except OSError: time.sleep(.4)
    raise TimeoutError('Port '+str(port))

def fresh_crypto():
    def node(name,domain,kind):
        return dict(Name=name,Domain=domain,EnableNodeOUs=True,
                    Specs=[dict(Hostname=kind,SANS=['localhost','127.0.0.1'])],Users={'Count':1})
    crypto={'OrdererOrgs':[node('Orderer','lab.test','orderer')],
            'PeerOrgs':[node(name,slug+'.lab.test','peer0') for name,slug,_ in ORG]}
    (N/'crypto.yaml').write_text(json.dumps(crypto))
    run('cryptogen','generate','--config=crypto.yaml','--output=.')
    for name,slug,_ in ORG:
        base=N/'peerOrganizations'/(slug+'.lab.test')
        user=base/'users'/('User1@'+base.name)/'msp'
        app=N/'clients'/name
        app.mkdir(parents=True)
        for source,dest in [(next((user/'signcerts').iterdir()),'user.pem'),
                            (next((user/'keystore').iterdir()),'key.pem'),
                            (base/'peers'/('peer0.'+base.name)/'tls/ca.crt','ca.pem')]:
            shutil.copyfile(source,app/dest)

def generate_channel():
    def organization(name,dom,port=None):
        msp=name+'MSP'
        folder='peerOrganizations' if port else 'ordererOrganizations'
        policies={k:dict(Type='Signature',Rule=f"OR('{msp}.{r}')") for k,r in
                  [('Readers','member'),('Writers','member'),('Admins','admin'),('Endorsement','peer')]}
        data=dict(Name=msp,ID=msp,MSPDir=str(N/folder/dom/'msp'),Policies=policies)
        if port: data.update(AnchorPeers=[dict(Host='127.0.0.1',Port=port)])
        else: data.update(OrdererEndpoints=[ORDER])
        return data
    def rule(s):return dict(Type='ImplicitMeta',Rule=s)
    policies={k:rule(v) for k,v in [('Readers','ANY Readers'),('Writers','ANY Writers'),('Admins','MAJORITY Admins')]}
    tls=str(ca/'server.crt')
    ordering=dict(OrdererType='etcdraft',BatchTimeout='500ms',BatchSize=dict(MaxMessageCount=10,
        AbsoluteMaxBytes=10485760,PreferredMaxBytes=524288),Capabilities={'V2_0':True},
        Organizations=[organization('Orderer','lab.test')],
        EtcdRaft={'Consenters':[dict(Host='127.0.0.1',Port=7050,ClientTLSCert=tls,ServerTLSCert=tls)]},
        Policies=dict(policies,BlockValidation=rule('ANY Writers')))
    app=dict(Capabilities={'V2_0':True},
        Policies=dict(policies,Endorsement=rule('MAJORITY Endorsement'),
                      LifecycleEndorsement=rule('MAJORITY Endorsement')),
        Organizations=[organization(n,s+'.lab.test',p) for n,s,p in ORG])
    config=dict(Capabilities={'V2_0':True},Policies=policies,Orderer=ordering,Application=app)
    (N/'configtx.yaml').write_text(json.dumps({'Profiles':{'Supply':config}},indent=2))
    run('configtxgen','-profile','Supply','-channelID',CH,'-outputBlock','supply.block')

def orderer():
    env=os.environ.copy()
    def setopt(**opts):env.update({'ORDERER_'+k:str(v) for k,v in opts.items()})
    setopt(GENERAL_BOOTSTRAPMETHOD='none',CHANNELPARTICIPATION_ENABLED='true',
        GENERAL_LOCALMSPID='OrdererMSP',GENERAL_LOCALMSPDIR=ca.parent/'msp',
        GENERAL_TLS_ENABLED='true',GENERAL_TLS_PRIVATEKEY=ca/'server.key',GENERAL_TLS_CERTIFICATE=ca/'server.crt',
        GENERAL_TLS_ROOTCAS='['+str(ca/'ca.crt')+']',GENERAL_CLUSTER_CLIENTCERTIFICATE=ca/'server.crt',
        GENERAL_CLUSTER_CLIENTPRIVATEKEY=ca/'server.key',GENERAL_CLUSTER_ROOTCAS='['+str(ca/'ca.crt')+']',
        ADMIN_TLS_ENABLED='true',ADMIN_TLS_PRIVATEKEY=ca/'server.key',ADMIN_TLS_CERTIFICATE=ca/'server.crt',
        ADMIN_TLS_CLIENTROOTCAS='['+str(ca/'ca.crt')+']',FILELEDGER_LOCATION=N/'blocks',
        CONSENSUS_WALDIR=N/'wal',CONSENSUS_SNAPDIR=N/'snapshots')
    start('orderer',['orderer'],env)
    wait(9443)
    args=['-o','127.0.0.1:9443','--ca-file',ca/'ca.crt','--client-cert',ca/'server.crt','--client-key',ca/'server.key']
    if CH not in run('osnadmin','channel','list',*args):
        print(run('osnadmin','channel','join',*args,'--channelID',CH,'--config-block','supply.block'))
    # Give the single Raft node a chance to elect itself before joining peers.
    time.sleep(2.5)

def peer_env(name,slug,port,admin=True):
    dom=slug+'.lab.test'
    org=N/'peerOrganizations'/dom
    peer=org/'peers'/('peer0.'+dom)
    addr=f'127.0.0.1:{port}'
    msp=org/'users'/('Admin@'+dom)/'msp' if admin else peer/'msp'
    opts=dict(ID=slug,LOCALMSPID=name+'MSP',MSPCONFIGPATH=msp,ADDRESS=addr,LISTENADDRESS=addr,
        FILESYSTEMPATH=N/('db-'+slug),CHAINCODELISTENADDRESS=f'127.0.0.1:{port+1}',
        GOSSIP_BOOTSTRAP=addr,GOSSIP_EXTERNALENDPOINT=addr,GOSSIP_ENDPOINT=addr,TLS_ENABLED='true',
        TLS_CERT_FILE=peer/'tls/server.crt',TLS_KEY_FILE=peer/'tls/server.key',TLS_ROOTCERT_FILE=peer/'tls/ca.crt')
    return dict(os.environ,**{'CORE_PEER_'+k:str(v) for k,v in opts.items()},
        # The upstream snapshot default points at /var/hyperledger, outside our
        # non-root data volume. Keep snapshots private and distinct for each peer.
        CORE_LEDGER_SNAPSHOTS_ROOTDIR=str(N/('snapshots-'+slug)),
        CORE_OPERATIONS_LISTENADDRESS=f'127.0.0.1:{port+3}',AGRI_CC_PORT=str(port+10))

def builder():
    # A local-only external builder. All peers install the same package. Each
    # peer uses its own local service address and independently executes the Java code.
    b=N/'builder'
    (b/'bin').mkdir(parents=True, exist_ok=True)
    for name,script in {
      'detect':"""grep -q '"type":"agrichain"' "$2/metadata.json" """,
      'build':"""printf '{"address":"127.0.0.1:%s","dial_timeout":"10s","tls_required":false}' "$AGRI_CC_PORT" > "$3/connection.json" """,
      'release':"""mkdir -p "$2/chaincode/server"
cp "$1/connection.json" "$2/chaincode/server/" """}.items():
        f=b/'bin'/name
        f.write_text('#!/bin/sh\nset -eu\n'+script+'\n')
        f.chmod(0o700)
    core=(DIST/'config/core.yaml').read_text()
    core=core.replace('endpoint: unix:///var/run/docker.sock','endpoint: ""')
    core=re.sub(r'(?ms)^    externalBuilders:.*?(?=^    # The maximum duration)',
        '    externalBuilders:\n      - name: agri\n        path: '+json.dumps(str(b))+
        '\n        propagateEnvironment: [AGRI_CC_PORT]\n\n',core,count=1)
    assert 'name: agri' in core
    (N/'core.yaml').write_text(core)
    shutil.copyfile(DIST/'config/orderer.yaml',N/'orderer.yaml')
    # Include a fingerprint of the actual contract source in the installed package.
    src=ROOT/'fabric/chaincode/src/main/java/in/agrichain/ledger/Custody.java'
    digest=hashlib.sha256(src.read_bytes()).hexdigest().encode()
    def pack(files):
        output=io.BytesIO()
        with tarfile.open(fileobj=output,mode='w') as tar:
            for name,data in files.items():
                info=tarfile.TarInfo(name)
                info.size=len(data)
                tar.addfile(info,io.BytesIO(data))
        import gzip
        return gzip.compress(output.getvalue(),mtime=0)
    pkg=pack({'metadata.json':b'{"type":"agrichain","label":"custody_2","path":""}',
              'code.tar.gz':pack({'source.sha256':digest})})
    (N/'custody.tar.gz').write_bytes(pkg)
    return 'custody_2:'+hashlib.sha256(pkg).hexdigest()

def deploy(package):
    admins=[peer_env(*org) for org in ORG]
    cp=str(ROOT/'fabric/chaincode/target/classes')+':'+str(ROOT/'fabric/chaincode/target/dependency/*')
    groups=[ORG] if COMPACT else [[org] for org in ORG]
    for group in groups:
        ports=[str(p+10) for _,_,p in group]
        label='compact' if COMPACT else group[0][1]
        start('cc-'+label,jvm(False)+['-cp',cp,'in.agrichain.ledger.Custody',*ports],
              dict(os.environ,CORE_CHAINCODE_ID_NAME=package))
    for name,slug,port in ORG:
        wait(port+10)
        start('peer-'+slug,['peer','node','start'],peer_env(name,slug,port,False))
    cc=['peer','lifecycle','chaincode']
    common=['-o',ORDER,'--tls','--cafile',ca/'ca.crt','--channelID',CH,'--name','custody','--version','2.0','--sequence','1']
    peers=[]
    for env,(name,slug,port) in zip(admins,ORG):
        wait(port)
        if not (N/('snapshots-'+slug)).is_dir():
            raise RuntimeError('Peer did not initialize its own snapshot directory: '+slug)
        if CH not in run('peer','channel','list',env=env).splitlines():
            run('peer','channel','join','-b','supply.block',env=env)
        if package not in run(*cc,'queryinstalled',env=env):
            run(*cc,'install','custody.tar.gz',env=env)
        peers.extend(['--peerAddresses',env['CORE_PEER_ADDRESS'],'--tlsRootCertFiles',env['CORE_PEER_TLS_ROOTCERT_FILE']])
        print(name+'MSP joined',CH,flush=True)
    state=N/'committed'
    if state.exists():
        if state.read_text()!=package:raise RuntimeError('Contract changed. Use a new AGRI_LAB directory.')
    else:
        for env in admins:
            run(*cc,'approveformyorg',*common,'--package-id',package,env=env)
        run(*cc,'commit',*common,*peers,env=admins[0])
        state.write_text(package)
    print(run(*cc,'querycommitted','-C',CH,'-n','custody',env=admins[0]))
    for env in admins:
        for attempt in range(6):
            try:
                run('peer','chaincode','query','-C',CH,'-n','custody','-c',
                    '{"Args":["VerifyBatch","AC-0000000000"]}',env=env,quiet=attempt<5)
                break
            except RuntimeError:
                check()
                if attempt==5: raise
                time.sleep(2)
    print('Three peers ready. Java chaincode',package,flush=True)

def main():
    N.mkdir(exist_ok=True,parents=True)
    for port in [7050,8443,9443]+[p+offset for _,_,p in ORG for offset in (0,1,3,10)]:
        with socket.socket() as s:
            s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
            s.bind(('127.0.0.1',port))
    package=builder()
    if not (N/'crypto.yaml').exists(): fresh_crypto()
    if not (N/'supply.block').exists():generate_channel()
    orderer()
    deploy(package)
    if '--network-only' in sys.argv:return
    (WORK/'data').mkdir(exist_ok=True)
    env=dict(os.environ,AGRICHAIN_FABRIC_DIR=str(N/'clients'),
        AGRICHAIN_DB_URL='jdbc:h2:file:'+str(WORK/'data/agri')+';DB_CLOSE_ON_EXIT=FALSE')
    address = '0.0.0.0' if PUBLIC_WEB else '127.0.0.1'
    start('web',jvm(True)+['-jar',str(ROOT/'target/AgriChain.jar'),'--server.address='+address],env)
    port=int(env.get('PORT',8080))
    wait(port)
    # Tomcat can open its socket before Spring finishes seeding examples.
    if env.get('AGRICHAIN_SAMPLES','true').lower()=='true':
        from urllib.request import urlopen
        for attempt in range(60):
            check()
            try:
                with urlopen(f'http://127.0.0.1:{port}/',timeout=15) as response:
                    if b'/trace/AC-FAB0000001' in response.read(): break
            except OSError: pass
            time.sleep(1)
        else: raise RuntimeError('Demo initialization incomplete. Check web.log.')
    print(f'Open http://localhost:{port} • Ctrl+C to stop • logs in {WORK}',flush=True)
    if '--test' in sys.argv:
        result=sp.run([sys.executable,str(ROOT/'scripts/fabric_test.py')],check=True,
                      env=dict(env,TEST_LOCAL_ONLY='false'),text=True,stdout=sp.PIPE)
        print(result.stdout,flush=True)
        code=re.search(r'Batch (AC-[0-9A-F]{10})',result.stdout)[1]
        ids=re.findall(r' tx ([a-f0-9]{64})',result.stdout)
        if len(ids)!=9: raise RuntimeError('Nine receipts expected')
        for org in ORG:
            history=run('peer','chaincode','query','-C',CH,'-n','custody','-c',
                        json.dumps({'Args':['GetBatchHistory',code]}),env=peer_env(*org))
            if [line.split('|')[7] for line in history.splitlines()]!=ids:
                raise RuntimeError('Peer history mismatch on '+org[0])
            print(org[0]+'MSP verified all nine transaction IDs')
    else:
        while True:check();time.sleep(2)

def shutdown(*args): raise KeyboardInterrupt()
if __name__=='__main__':
    signal.signal(signal.SIGTERM,shutdown)
    try:main()
    except KeyboardInterrupt:pass
    finally:
        for p,_ in reversed(proc):
            if p.poll() is None: os.killpg(p.pid,signal.SIGTERM)
        for p,_ in proc:
            try:p.wait(timeout=12)
            except sp.TimeoutExpired:p.kill()
