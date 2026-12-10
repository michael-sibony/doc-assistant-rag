package io.github.michaelsibony.docassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DocAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocAssistantApplication.class, args);
    }
}
