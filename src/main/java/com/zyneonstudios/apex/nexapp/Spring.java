package com.zyneonstudios.apex.nexapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.PortInUseException;

@SpringBootApplication
public class Spring {
    protected static void startWebServer(String[] args) {
        while (Main.getPort() <= 65535) {
            try {
                new SpringApplicationBuilder(Spring.class)
                        .headless(false)
                        .properties("logging.level.root=WARN", "server.error.include-message=always",
                                "server.address=127.0.0.1", "server.port=" + Main.getPort())
                        .run(args);
                return;
            } catch (Exception ex) {
                Throwable cause = ex;
                while (cause != null && !(cause instanceof PortInUseException)) cause = cause.getCause();
                if (cause == null) throw ex;
                Main.setPort(Main.getPort() + 1);
            }
        }
        throw new IllegalStateException("No available port for the NEX desktop server");
    }
}
