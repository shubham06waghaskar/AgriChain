package in.agrichain;

public enum EventType {
    HANDOFF("Handoff"), TRANSPORT("Transport update"), DELIVERED("Delivered to store");
    private final String label;
    EventType(String label) { this.label = label; }
    public String getLabel() { return label; }

    String status(Account recipient) {
        return switch (this) {
            case HANDOFF -> recipient.role == Role.RETAILER ? "At retailer" : "With distributor";
            case TRANSPORT -> "In transit";
            case DELIVERED -> "Delivered";
        };
    }
}
