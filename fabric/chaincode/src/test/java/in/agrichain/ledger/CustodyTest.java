package in.agrichain.ledger;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CustodyTest {
    static final String F="FARMER:1", D="DISTRIBUTOR:2", R="RETAILER:3";
    static List<String> op(int n,String action,String from,String to) {
        return List.of("AC-0123456789",""+n,action,(""+n).repeat(64),(""+(n+1)).repeat(64),from,to);
    }
    static Custody.State start() {
        return Custody.advance(null,"FarmMSP",op(0,"RegisterBatch",F,"-"));
    }

    @Test void rejectsRegistrationAndDeliveryByWrongOrg() {
        assertThrows(IllegalArgumentException.class,()->Custody.advance(null,"TransitMSP",op(0,"RegisterBatch",F,"-")));
        assertThrows(IllegalArgumentException.class,()->Custody.advance(start(),"FarmMSP",op(1,"MarkDelivered",F,"-")));
    }
    @Test void recipientMustDecideBeforeAnotherUpdate() {
        var pending=Custody.advance(start(),"FarmMSP",op(1,"RequestHandoff",F,D));
        assertThrows(IllegalArgumentException.class,()->Custody.advance(pending,"FarmMSP",op(2,"AcceptHandoff",F,D)));
        assertThrows(IllegalArgumentException.class,()->Custody.advance(pending,"FarmMSP",op(2,"AddTransportEvent",F,"-")));
        assertThrows(IllegalArgumentException.class,()->Custody.advance(pending,"RetailMSP",op(2,"AcceptHandoff",F,R)));
        var rejected=Custody.advance(pending,"TransitMSP",op(2,"RejectHandoff",F,D));
        assertEquals(F,rejected.holder());
        assertEquals("-",rejected.pending());
    }
    @Test void retailerCanCloseExactlyOnce() {
        var p=Custody.advance(start(),"FarmMSP",op(1,"RequestHandoff",F,R));
        var accepted=Custody.advance(p,"RetailMSP",op(2,"AcceptHandoff",F,R));
        assertEquals(R,accepted.holder());
        var closed=Custody.advance(accepted,"RetailMSP",op(3,"MarkDelivered",R,"-"));
        assertTrue(closed.delivered());
        assertThrows(IllegalArgumentException.class,()->Custody.advance(closed,"RetailMSP",op(4,"MarkDelivered",R,"-")));
    }
    @Test void rejectsGapAndWrongDigest() {
        assertThrows(IllegalArgumentException.class,()->Custody.advance(start(),"FarmMSP",op(2,"AddTransportEvent",F,"-")));
        var tampered=new java.util.ArrayList<>(op(1,"AddTransportEvent",F,"-"));
        tampered.set(3,"d".repeat(64));
        assertThrows(IllegalArgumentException.class,()->Custody.advance(start(),"FarmMSP",tampered));
    }
}
