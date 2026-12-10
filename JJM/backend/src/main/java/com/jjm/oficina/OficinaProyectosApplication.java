package com.jjm.oficina;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OficinaProyectosApplication {

    public static void main(String[] args) {
        tools.jackson.core.StreamReadConstraints.overrideDefaultStreamReadConstraints(tools.jackson.core.StreamReadConstraints.builder().maxStringLength(145_000_000).build());
        SpringApplication.run(OficinaProyectosApplication.class, args);
    }
}