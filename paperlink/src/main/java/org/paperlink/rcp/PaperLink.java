package org.paperlink.rcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Arrays;

@SpringBootApplication
@EnableScheduling
public class PaperLink {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        if (args.length > 0) {
            switch (args[0]) {
                case "probe" -> {
                    RadioProbe.run(Arrays.copyOfRange(args, 1, args.length));
                    return;
                }
                case "--help", "-h" -> {
                    System.out.println("PaperLink RCP: start without arguments, or use probe --profile NAME --port DEVICE [--channel 25 --listen 60 --verbose]. See README.md.");
                    return;
                }
                default -> { /* Spring Boot command-line properties. */ }
            }
        }
        SpringApplication.run(PaperLink.class, args);
    }
}
