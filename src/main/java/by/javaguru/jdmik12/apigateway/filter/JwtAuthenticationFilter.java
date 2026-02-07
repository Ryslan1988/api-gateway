package by.javaguru.jdmik12.apigateway.filter;

import by.javaguru.jdmik12.apigateway.model.ValidationTokenResponse;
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

@Component
public class JwtAuthenticationFilter extends AbstractGatewayFilterFactory<JwtAuthenticationFilter.Config> {
    private static final String IDENTITY_SERVICE_PATH = "/api/v1/auth/validate?token=";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String TOKEN_PREFIX = "token ";
    private static final String USER_AUTHENTICATED = "X-User-Authenticated";
    private static final String USER_NAME = "X-User-Name";
    private static final String USER_ROLE = "X-User-Role";
    private static final String ERROR_MESSAGE = "X-Error-Message";
    private static final String ERROR_MESSAGE_AUTH_HEADER = "Missing or invalid Authorization header";
    private static final String USER_AUTHENTICATED_VALUE = "true";

    private final WebClient identityWebClient;

    public JwtAuthenticationFilter(WebClient identityWebClient) {
        super(Config.class);
        this.identityWebClient = identityWebClient;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

            if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
                return this.onError(exchange, ERROR_MESSAGE_AUTH_HEADER, HttpStatus.UNAUTHORIZED);
            }
            String token = authHeader.substring(BEARER_PREFIX.length());

            return identityWebClient
                    .get()
                    .uri(uriBuilder -> uriBuilder.path(IDENTITY_SERVICE_PATH).queryParam(TOKEN_PREFIX, token).build())
                    .retrieve()
                    .bodyToMono(ValidationTokenResponse.class)
                    .flatMap(validationTokenResponse -> {
                        if (validationTokenResponse.isValid()) {
                            ServerHttpRequest modifiedRequest = exchange.getRequest()
                                    .mutate()
                                    .headers(httpHeaders -> {
                                        httpHeaders.remove(USER_AUTHENTICATED);
                                        httpHeaders.remove(USER_NAME);
                                        httpHeaders.remove(USER_ROLE);
                                    })
                                    .header(USER_AUTHENTICATED, USER_AUTHENTICATED_VALUE)
                                    .header(USER_NAME, validationTokenResponse.username())
                                    .header(USER_ROLE, validationTokenResponse.role())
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

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus httpStatus) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(httpStatus);
        response.getHeaders().add(ERROR_MESSAGE, message);
        return response.setComplete();
    }

    public static class Config {
    }
}
