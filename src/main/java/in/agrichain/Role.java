package in.agrichain;

public enum Role {
    FARMER("Farmer"), DISTRIBUTOR("Distributor"), RETAILER("Retailer"),
    CONSUMER("Consumer"), ADMIN("Administrator");

    private final String label;
    Role(String label) { this.label = label; }
    public String getLabel() { return label; }
    public boolean canReceive() { return this == DISTRIBUTOR || this == RETAILER; }
}
