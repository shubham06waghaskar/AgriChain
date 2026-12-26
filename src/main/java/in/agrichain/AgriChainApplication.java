package in.agrichain;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class AgriChainApplication {
    public static void main(String[] args) {
        SpringApplication.run(AgriChainApplication.class, args);
    }

    @Bean
    Clock appClock() {
        return Clock.system(ZoneId.of("Asia/Kolkata"));
    }
}
