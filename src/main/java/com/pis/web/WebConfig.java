package com.pis.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Ajusta si tus html están en otra carpeta
        Path htmlDir = Paths.get("data").resolve("html").toAbsolutePath();

        registry.addResourceHandler("/files/**")
                .addResourceLocations("file:" + htmlDir.toString() + "/");
    }
}
