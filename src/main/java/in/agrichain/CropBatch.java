package in.agrichain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

@Entity
@Table(name="crop_batches")
public class CropBatch {
    @Id @Column(length=16)
    String code;
    @Column(nullable=false, length=80)
    String crop;
    @Column(nullable=false, precision=11, scale=2)
    BigDecimal quantity;
    @Column(nullable=false)
    LocalDate harvest;
    @Column(nullable=false, length=120)
    String origin;
    @ManyToOne(optional=false)
    Account farmer;
    @Column(nullable=false)
    LocalDateTime registeredAt;
    @Column(nullable=false, length=64)
    String batchHash;
    boolean sample;
    Boolean anchored;
    Boolean confirmationRequired;
    @ManyToOne
    Account pending;
    public boolean isAnchored() { return Boolean.TRUE.equals(anchored); }
    public boolean isConfirmationRequired() { return isAnchored() || Boolean.TRUE.equals(confirmationRequired); }
    public Account getPending() { return pending; }

    // These fields are updated together with each appended event and checked by replay.
    @ManyToOne(optional=false)
    Account holder;
    int eventCount;
    @Column(nullable=false, length=64)
    String head;
    @Column(nullable=false)
    String status;
    @Column(nullable=false)
    LocalDateTime updatedAt;

    @Version
    Long version;

    protected CropBatch() {}

    public String getCode() { return code; }
    public String getCrop() { return crop; }
    public String getWeight() { return quantity.stripTrailingZeros().toPlainString() + " kg"; }
    public LocalDate getHarvest() { return harvest; }
    public String getOrigin() { return origin; }
    public Account getFarmer() { return farmer; }
    public Account getHolder() { return holder; }
    public LocalDateTime getRegisteredAt() { return registeredAt; }
    public String getBatchHash() { return batchHash; }
    public boolean isSample() { return sample; }
    public int getEventCount() { return eventCount; }
    public String getHead() { return head; }
    public String getStatus() { return status; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public String getArtwork() {
        String key = crop.toLowerCase(Locale.ROOT);
        if (key.contains("tomato")) return "tomato";
        if (key.contains("grape")) return "grapes";
        if (key.contains("onion")) return "onion";
        return "plant";
    }
}
