package in.agrichain.ledger;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.hyperledger.fabric.contract.ClientIdentity;
import org.hyperledger.fabric.shim.*;

// Each organization signs on behalf of its own members. Personal details stay in Spring.
public final class Custody extends ChaincodeBase {
    private static final Map<String,String> ORGS = Map.of(
        "FARMER", "FarmMSP", "DISTRIBUTOR", "TransitMSP", "RETAILER", "RetailMSP");

    public static void main(String[] args) throws Exception {
        if (args.length==0) throw new IllegalArgumentException("Missing chaincode port");
        // Each peer needs its own stream handler. The small demo shares JVM classes,
        // while the default lab launches this entry point separately for every peer.
        boolean first = true;
        for (String address : args) {
            int port = Integer.parseInt(address);
            var contract = new Custody();
            contract.processEnvironmentOptions();
            contract.validateOptions();
            var settings = contract.getChaincodeConfig();
            if (first) {
                org.hyperledger.fabric.metrics.Metrics.initialize(settings);
                org.hyperledger.fabric.traces.Traces.initialize(settings);
                first = false;
            }
            Thread listener = new Thread(() -> {
                try { serve(contract,port); }
                catch (Exception e) {
                    e.printStackTrace();
                    System.exit(1);
                }
            }, "custody-" + port);
            listener.start();
        }
    }

    private static void serve(Custody contract, int port) throws Exception {
        var config = new ChaincodeServerProperties();
        config.setServerAddress(new InetSocketAddress("127.0.0.1", port));
        config.setTlsEnabled(false); // peer and chaincode must run on the same trusted host
        new NettyChaincodeServer(contract, config).start();
    }

    @Override public Response init(ChaincodeStub stub) { return newSuccessResponse(); }

    static void require(boolean ok, String why) {
        if (!ok) throw new IllegalArgumentException(why);
    }
    static String role(String id) {
        require(id.matches("(FARMER|DISTRIBUTOR|RETAILER):[1-9][0-9]{0,18}"),"Invalid account reference");
        return id.split(":")[0];
    }

    // Snapshot fields are derived from ordered operations, never supplied by the caller.
    record State(int step, String hash, String holder, String pending, boolean delivered) {
        static State parse(String record) {
            if (record == null || record.isEmpty()) return null;
            String[] f = record.split("\\|",-1);
            return new State(Integer.parseInt(f[1]),f[4],f[8],f[9],Boolean.parseBoolean(f[10]));
        }
        String suffix() { return holder+"|"+pending+"|"+delivered; }
    }

    // Input fields are code, step, action, previous hash, new hash, prior holder, recipient.
    static State advance(State prior, String org, List<String> a) {
        require(a.size()==7 && a.get(0).matches("AC-[0-9A-F]{10}"),"Invalid batch");
        String op=a.get(2), prev=a.get(3), hash=a.get(4), from=a.get(5), to=a.get(6);
        require(hash.matches("[a-f0-9]{64}") && !hash.equals(prev),"Invalid new hash");
        String signer=from;
        String holder=from, pending="-";
        boolean delivered=false;
        int step=prior==null ? 0 : prior.step()+1;
        require(a.get(1).equals(String.valueOf(step)),"Step conflict");
        if (prior==null) {
            require(op.equals("RegisterBatch") && role(from).equals("FARMER") && to.equals("-")
                && prev.equals("0".repeat(64)), "Invalid registration");
        } else {
            require(!prior.delivered && prior.hash.equals(prev) && prior.holder.equals(from),
                    "Closed batch, wrong holder or stale head");
            if (!prior.pending.equals("-")) {
                require(prior.pending.equals(to) && (op.equals("AcceptHandoff") || op.equals("RejectHandoff")),
                        "Awaiting the named recipient");
                signer=to;
                if (op.equals("AcceptHandoff")) holder=to;
            } else switch (op) {
                case "RequestHandoff" -> {
                    require(!role(to).equals("FARMER") && !from.equals(to),"Invalid recipient");
                    pending=to;
                }
                case "AddTransportEvent" -> require(to.equals("-"),"Unexpected recipient");
                case "MarkDelivered" -> {
                    require(to.equals("-") && role(from).equals("RETAILER"),"Retailer only");
                    delivered=true;
                }
                default -> throw new IllegalArgumentException("Invalid transition");
            }
        }
        require(org.equals(ORGS.get(role(signer))),"Wrong signing organization");
        return new State(step,hash,holder,pending,delivered);
    }

    @Override public Response invoke(ChaincodeStub stub) {
        try {
            String fn=stub.getFunction();
            List<String> a=stub.getParameters();
            require(!a.isEmpty() && a.get(0).matches("AC-[0-9A-F]{10}"),"Invalid code");
            String key="batch:"+a.get(0);
            String last=stub.getStringState(key);
            State prior=State.parse(last);
            if ("VerifyBatch".equals(fn)) return result(last);
            if ("GetBatchHistory".equals(fn)) {
                StringBuilder history=new StringBuilder();
                if (prior!=null) for (int n=0; n<=prior.step; n++)
                    history.append(stub.getStringState(key+":"+n)).append('\n');
                return result(history.toString());
            }
            require(a.size()==7 && fn.equals(a.get(2)),"Wrong operation");
            String entry=key+":"+a.get(1);
            String existing=stub.getStringState(entry);
            String payload=String.join("|",a)+"|";
            String org=new ClientIdentity(stub).getMSPID();
            if (existing!=null && !existing.isEmpty()) {
                // A commit may have succeeded just before the gateway timed out.
                State before="0".equals(a.get(1)) ? null : State.parse(stub.getStringState(
                    key+":"+(Integer.parseInt(a.get(1))-1)));
                advance(before,org,a);
                require(existing.startsWith(payload),"Conflicting duplicate");
                return result(existing);
            }
            State next=advance(prior,org,a);
            String record=payload+stub.getTxId()+"|"+next.suffix();
            stub.putStringState(entry,record);
            stub.putStringState(key,record);
            return result(record);
        } catch (IllegalArgumentException ex) { return newErrorResponse(ex.getMessage()); }
        catch (Exception ex) { return newErrorResponse("Unable to validate Fabric identity or state"); }
    }
    private Response result(String s) {
        return newSuccessResponse((s==null?"":s).getBytes(StandardCharsets.UTF_8));
    }
}
