package by.javaguru.jdmik12.apigateway.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {
    @Value("${integration.identity-url}")
    private String identityService;

    @Bean
    @LoadBalanced
    public WebClient identityWebClient(WebClient.Builder webClientBuilder) {
        return webClientBuilder
                .baseUrl(identityService)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

}
