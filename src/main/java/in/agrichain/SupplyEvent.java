package in.agrichain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="supply_events", uniqueConstraints=@UniqueConstraint(columnNames={"batch_code", "step_no"}))
public class SupplyEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    Long id;
    @ManyToOne(optional=false, fetch=FetchType.LAZY)
    @JoinColumn(name="batch_code")
    CropBatch batch;
    @Column(name="step_no", nullable=false)
    int step;
    @ManyToOne(optional=false)
    Account handler;
    @ManyToOne
    Account recipient;
    @Enumerated(EnumType.STRING) @Column(nullable=false)
    EventType type;
    @Column(nullable=false, length=120)
    String location;
    @Column(nullable=false, length=300)
    String note;
    @Column(nullable=false)
    LocalDateTime occurredAt;
    @Column(nullable=false, length=64)
    String previousHash;
    @Column(nullable=false, length=64)
    String eventHash;

    protected SupplyEvent() {}

    public int getStep() { return step; }
    public Account getHandler() { return handler; }
    public Account getRecipient() { return recipient; }
    public EventType getType() { return type; }
    public String getLocation() { return location; }
    public String getNote() { return note; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public String getPreviousHash() { return previousHash; }
    public String getEventHash() { return eventHash; }
}
