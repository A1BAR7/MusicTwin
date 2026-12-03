package com.musictwin;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

@SpringBootApplication
public class MusicTwinApplication implements WebMvcConfigurer {
    @Value("${musictwin.results-directory}")
    private String resultsDirectory;

    public static void main(String[] args) {
        SpringApplication.run(MusicTwinApplication.class, args);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(resultsDirectory).toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/results/*.csv")
                .addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}
