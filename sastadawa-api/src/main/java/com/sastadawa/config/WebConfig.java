package com.sastadawa.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** In dev the Vite proxy avoids CORS; this covers opening the UI from another origin (e.g. phone on LAN). */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*", "http://192.168.*.*:*")
                .allowedMethods("GET", "POST", "PUT", "DELETE");
    }

    /** Runs scans in the background so the upload request returns a scanId right away. */
    @Bean(destroyMethod = "shutdown")
    public ExecutorService scanExecutor() {
        return Executors.newFixedThreadPool(4);
    }
}
