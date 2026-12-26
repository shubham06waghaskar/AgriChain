package in.agrichain;

public enum EventType {
    HANDOFF("Handoff"), TRANSPORT("Transport update"), DELIVERED("Delivered to store"),
    REQUEST("Handoff requested"), ACCEPT("Handoff accepted"), REJECT("Handoff declined");

    private final String label;
    EventType(String label) { this.label = label; }
    public String getLabel() { return label; }
    boolean decision() { return this==ACCEPT || this==REJECT; }
    boolean transfers() { return this==HANDOFF || this==ACCEPT; }
    boolean hasRecipient() { return transfers() || this==REQUEST || this==REJECT; }

    String status(Account recipient) {
        return switch (this) {
            case HANDOFF, ACCEPT -> recipient.role == Role.RETAILER ? "At retailer" : "With distributor";
            case TRANSPORT -> "In transit";
            case DELIVERED -> "Delivered";
            case REQUEST -> "Awaiting acceptance";
            case REJECT -> "Handoff declined";
        };
    }
}
