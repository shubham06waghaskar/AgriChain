package in.agrichain;

import jakarta.persistence.*;

@Entity
@Table(name="accounts")
public class Account {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    Long id;
    @Column(nullable=false, unique=true)
    String email;
    @Column(nullable=false, length=80)
    String name;
    String address;
    String mobile;
    @Column(nullable=false)
    String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable=false)
    Role role;
    boolean enabled;

    protected Account() {}

    Account(String email, String name, String address, String mobile, String hash, Role role, boolean enabled) {
        this.email = email;
        this.name = name;
        this.address = address;
        this.mobile = mobile;
        this.passwordHash = hash;
        this.role = role;
        this.enabled = enabled;
    }

    public String getName() { return name; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public boolean isFarmer() { return role == Role.FARMER; }
    public boolean isAdmin() { return role == Role.ADMIN; }
    public boolean isConsumer() { return role == Role.CONSUMER; }
}
