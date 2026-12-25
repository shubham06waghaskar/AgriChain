package in.agrichain;

import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class Forms {
    private Forms() {}

    public record Signup(
        @NotBlank @Size(min=2, max=80) String name,
        @NotBlank @Email @Size(max=200) String email,
        @Size(max=180) String address,
        @Pattern(regexp="(?:\\+?[0-9]{10,15})?", message="Enter 10 to 15 digits.") String mobile,
        @NotNull Role role,
        @NotBlank @Size(min=10, max=72)
        @Pattern(regexp="(?s)(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9]).+",
                 message="Include uppercase and lowercase letters and a number.") String password) {}

    public record Batch(
        @NotBlank @Size(min=2,max=80) String crop,
        @NotNull @DecimalMin("0.01") @Digits(integer=9, fraction=2) BigDecimal quantity,
        @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate harvest,
        @NotBlank @Size(min=2,max=120) String origin) {}

    public record Update(
        @NotNull EventType type,
        @NotBlank @Size(min=2,max=120) String location,
        @Email @Size(max=200) String recipient,
        @Size(max=300) String note,
        @NotBlank @Pattern(regexp="[0-9a-f]{64}") String head) {}
}
