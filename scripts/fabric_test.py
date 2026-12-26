"""Exercise real Spring MVC, CSRF, Fabric commits and a signed-out QR scan on the local lab."""
from http.cookiejar import CookieJar
import os, re, secrets, time
from urllib import request, parse, error

BASE='http://127.0.0.1:'+os.environ.get('PORT','8080')
LOCAL=os.getenv('TEST_LOCAL_ONLY')=='true'
suffix=secrets.token_hex(4)
password='Test1!'+secrets.token_hex(12)
def email(role):return role+suffix+'@example.test'

def field(html,name):
    return re.search(r'name="'+name+r'"[^>]*value="([^"]+)"',html)[1]

class User:
    def __init__(self,role=None):
        self.http=request.build_opener(request.HTTPCookieProcessor(CookieJar()))
        if role:
            self.get('/register')
            self.post('/register',name='Demo '+role,email=email(role),password=password,role=role.upper())
            assert self.path=='/login?created'
            self.post('/login',email=email(role),password=password)
            assert self.path=='/dashboard'

    def get(self,path,body=None,headers=None):
        req=request.Request(BASE+path,data=body,headers=headers or {})
        with self.http.open(req,timeout=40) as res:
            self.page=res.read().decode()
            self.path=res.geturl().removeprefix(BASE)
        return self.page

    def post(self,path,**fields):
        fields['_csrf']=field(self.page,'_csrf')
        self.get(path,parse.urlencode(fields).encode())

    def scan(self,png):
        token=field(self.get('/scan'),'_csrf').encode()
        parts=(b'--agri\r\nContent-Disposition: form-data; name="_csrf"\r\n\r\n'+token+
            b'\r\n--agri\r\nContent-Disposition: form-data; name="photo"; filename="label.png"\r\n'
            b'Content-Type: image/png\r\n\r\n'+png+b'\r\n--agri--\r\n')
        self.get('/scan',parts,{'Content-Type':'multipart/form-data; boundary=agri'})

    def wait(self,n,status):
        start=time.monotonic()
        while True:
            html=self.get(trace)
            if LOCAL or 'data-proof="Confirmed"' in html: break
            assert 'data-proof="Pending"' in html and time.monotonic()-start<75, re.findall('data-proof="(.*?)"',html)
            time.sleep(1)
        assert 'Hash chain verified' in html and status in html
        assert html.count('<li>')==n+1, (n,html.count('<li>'))
        if not LOCAL:
            ids=re.findall(r'<code>([a-f0-9]{64})</code>',html.split('class="columns"')[0])
            assert len(ids)==len(set(ids))==n+1
            print(n,status,'tx',ids[-1],flush=True)
        else:
            assert 'No Fabric transaction' in html
        print('Elapsed including commit polling (s)',round(time.monotonic()-start,2),flush=True)

    def event(self,kind,n,state,recipient=None):
        self.get(trace)
        self.post('/batches/'+code+'/events',head=field(self.page,'head'),type=kind,
                  location='Pune',note='Local acceptance test',recipient=email(recipient) if recipient else '')
        self.wait(n,state)

if __name__=='__main__':
    f,d,r=User('farmer'),User('distributor'),User('retailer')
    guest=User()
    assert 'No Fabric transaction' in guest.get('/trace/AC-1001')
    f.get('/batches/new')
    f.post('/batches',crop='Sugarcane',quantity='1750.50',harvest='2026-01-01',origin='Baramati')
    trace=f.path
    assert re.fullmatch('/trace/AC-[0-9A-F]{10}',trace)
    code=trace.split('/')[-1]
    print('Batch',code,flush=True)
    png=guest.http.open(BASE+trace+'/qr.png').read()
    f.wait(0,'Registered')
    f.event('HANDOFF',1,'Awaiting acceptance','distributor')
    assert 'id="add"' not in f.page
    assert 'Waiting for your decision' in d.get('/dashboard')
    assert 'Accept handoff' in d.get(trace) and 'Accept handoff' not in r.get(trace)
    try:
        r.post('/batches/'+code+'/events',head=field(d.page,'head'),type='ACCEPT',location='Pune')
        raise AssertionError('Wrong recipient accepted')
    except error.HTTPError as exc:
        assert exc.code==403
    d.event('REJECT',2,'Handoff declined')
    f.event('HANDOFF',3,'Awaiting acceptance','distributor')
    d.event('ACCEPT',4,'With distributor')
    d.event('TRANSPORT',5,'In transit')
    d.event('HANDOFF',6,'Awaiting acceptance','retailer')
    r.event('ACCEPT',7,'At retailer')
    r.event('DELIVERED',8,'Delivered')
    assert 'id="add"' not in r.page
    guest.scan(png)
    assert guest.path==trace and 'Delivered' in guest.page and '@example.test' not in guest.page
    assert LOCAL or 'data-proof="Confirmed"' in guest.page
    assert code in f.get('/dashboard')
    if not LOCAL:
        demo_path='/trace/AC-FAB0000001'
        assert demo_path in guest.get('/')
        assert 'data-proof="Confirmed"' in guest.get(demo_path)
        assert 'Sugarcane' in guest.page and '9 ledger entries' in guest.page
        receipts=re.findall(r'<code>([a-f0-9]{64})</code>',guest.page.split('class="columns"')[0])
        assert len(receipts)==len(set(receipts))==9
        guest.scan(guest.http.open(BASE+demo_path+'/qr.png').read())
        assert guest.path==demo_path and 'data-proof="Confirmed"' in guest.page
        print('PASS • read-only sugarcane example and all nine Fabric receipts verified')
    print('PASS • declined once, accepted twice, delivered, original label verified as guest',flush=True)
