package by.javaguru.jdmik12.apigateway.filter;

import by.javaguru.jdmik12.apigateway.model.ValidationTokenResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends AbstractGatewayFilterFactory<JwtAuthenticationFilter.Config> {
    private final String IDENTITY_SERVICE = "identity-service";
    private final String IDENTITY_SERVICE_PATCH = "/api/v1/auth/validate?token=";

    @Value("${jwt.token.secret-key}")
    private String secret;

    private final WebClient.Builder webClientBuilder;
    private final DiscoveryClient discoveryClient;

    public JwtAuthenticationFilter(WebClient.Builder webClientBuilder, DiscoveryClient discoveryClient) {
        super(Config.class);
        this.webClientBuilder = webClientBuilder;
        this.discoveryClient = discoveryClient;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                return this.onError(exchange, "Missing or invalid Authorization header", HttpStatus.UNAUTHORIZED);
            }

            return webClientBuilder.build()
                    .get()
                    .uri(getServiceBaseUrl(IDENTITY_SERVICE) + IDENTITY_SERVICE_PATCH + authHeader)
                    .retrieve()
                    .bodyToMono(ValidationTokenResponse.class)
                    .flatMap(isAuthenticated -> {
                        if (isAuthenticated.isValid()) {
                            ServerHttpRequest modifiedRequest = exchange.getRequest()
                                    .mutate()
                                    .header("X-User-Authenticated", "true")
                                    .header("X-User-Name", isAuthenticated.username())
                                    .header("X-User-Role", isAuthenticated.role())
                                    .build();
                            return chain.filter(exchange.mutate().request(modifiedRequest).build());
                        } else {
                            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                            return exchange.getResponse().setComplete();
                        }
                    })
                    .onErrorResume(e -> {
                        exchange.getResponse().setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
                        return exchange.getResponse().setComplete();
                    });
        };
    }

    private String getServiceBaseUrl(String serviceId) {
        List<ServiceInstance> instances = discoveryClient.getInstances(serviceId);

        Optional<ServiceInstance> instanceOpt = instances.stream().findFirst();

        return instanceOpt.map(instance -> instance.getUri().toString())
                .orElse("Service not found or no instances available");
    }

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus httpStatus) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(httpStatus);
        response.getHeaders().add("X-Error-Message", message);
        return response.setComplete();
    }

    public static class Config {
    }
}
