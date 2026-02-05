package by.javaguru.jdmik12.apigateway.model;

public record ValidationTokenResponse(
        boolean isValid,
        String username,
        String role
) {
}
