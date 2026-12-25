package org.paperlink.rcp;

import org.paperlink.rcp.service.Services;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class ApplicationConfiguration {
    @Bean
    public Config config(Environment environment) {
        Map<String,String> values = new HashMap<>();
        for (String name : List.of("OEPL_DB", "OEPL_CHANNEL", "OEPL_MAC", "OEPL_PORT",
                "OEPL_RADIO_PROFILE", "OEPL_BAUDRATE", "OEPL_RTSCTS", "OEPL_XONXOFF",
                "OEPL_HTTP_HOST", "OEPL_HTTP_PORT", "OEPL_RADIO_ENABLED", "OEPL_RADIO_SETTINGS_MANAGED")) {
            String value = environment.getProperty(name);
            if (value != null) values.put(name, value);
        }
        return Config.fromEnvironment(values);
    }

    @Bean(destroyMethod = "close")
    public Services services(Config config) {
        Services services = new Services(config);
        services.initialize();
        services.startRadio();
        return services;
    }
}
