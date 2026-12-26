package in.agrichain;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.PreDestroy;
import io.grpc.*;
import org.hyperledger.fabric.client.*;
import org.hyperledger.fabric.client.identity.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class FabricClient {
    private final Map<Role,Gateway> gateways=new EnumMap<>(Role.class);
    private final List<ManagedChannel> channels=new ArrayList<>();

    FabricClient(@Value("${agrichain.fabric-dir:}") String dir) throws Exception {
        if (dir.isBlank()) return;
        Path root=Path.of(dir);
        try {
            connect(root, Role.FARMER,"Farm",7051);
            connect(root, Role.DISTRIBUTOR,"Transit",8051);
            connect(root, Role.RETAILER,"Retail",9051);
        } catch (Exception ex) {
            close();
            throw ex;
        }
    }
    private void connect(Path root, Role role, String org, int port) throws Exception {
        Path path=root.resolve(org);
        var id=new X509Identity(org+"MSP",Identities.readX509Certificate(Files.readString(path.resolve("user.pem"))));
        var signer=Signers.newPrivateKeySigner(Identities.readPrivateKey(Files.readString(path.resolve("key.pem"))));
        var tls=TlsChannelCredentials.newBuilder().trustManager(path.resolve("ca.pem").toFile()).build();
        var channel=Grpc.newChannelBuilderForAddress("127.0.0.1",port,tls).build();
        channels.add(channel);
        gateways.put(role,Gateway.newInstance().identity(id).signer(signer).connection(channel)
            .evaluateOptions(o->o.withDeadlineAfter(4,TimeUnit.SECONDS))
            .endorseOptions(o->o.withDeadlineAfter(10,TimeUnit.SECONDS))
            .submitOptions(o->o.withDeadlineAfter(5,TimeUnit.SECONDS))
            .commitStatusOptions(o->o.withDeadlineAfter(15,TimeUnit.SECONDS)).connect());
    }
    boolean enabled() { return !gateways.isEmpty(); }
    private Contract contract(Role signer) {
        return gateways.get(signer).getNetwork("supply").getContract("custody");
    }
    String commit(LedgerRecord record) throws Exception {
        var args=record.args();
        // submitTransaction waits for validation and commit. An idempotent retry returns
        // the first transaction's ID rather than claiming a second custody transfer.
        byte[] result=contract(record.signer()).submitTransaction(args[2],args);
        return record.validateReceipt(new String(result,StandardCharsets.UTF_8));
    }
    String query(String fn,String code) throws Exception {
        return new String(contract(Role.FARMER).evaluateTransaction(fn,code),StandardCharsets.UTF_8);
    }
    @PreDestroy void close() {
        gateways.values().forEach(Gateway::close);
        channels.forEach(ManagedChannel::shutdownNow);
    }
}
