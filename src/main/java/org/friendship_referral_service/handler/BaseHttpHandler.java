package org.friendship_referral_service.handler;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.exception.BadRequestException;
import org.friendship_referral_service.exception.ConflictException;
import org.friendship_referral_service.exception.EndpointNotFoundException;
import org.friendship_referral_service.exception.EntityNotFoundException;
import org.friendship_referral_service.exception.ForbiddenException;
import org.friendship_referral_service.exception.InvalidReferralCodeException;
import org.friendship_referral_service.exception.UnauthorizedException;
import org.friendship_referral_service.exception.UserAlreadyExistsException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.friendship_referral_service.util.UuidUtils.isValidUuid;

@Slf4j
@RequiredArgsConstructor
public abstract class BaseHttpHandler implements HttpHandler {

    private static final String USER_ID_HEADER = "X-User-Id";

    protected static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    static {
        MAPPER.coercionConfigFor(LogicalType.Textual)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    }

    private final UserDao userDao;

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().toString();
        String userId = exchange.getRequestHeaders().getFirst(USER_ID_HEADER);

        log.info("Incoming request: {} {} (X-User-Id={})", method, path, userId != null ? userId : "none");

        try {
            handleRequest(exchange);
        } catch (UnauthorizedException e) {
            log.warn("401 Unauthorized on {} {}: {}", method, path, e.getMessage());
            sendError(exchange, 401, e.getMessage());
        } catch (ForbiddenException e) {
            log.warn("403 Forbidden on {} {}: {}", method, path, e.getMessage());
            sendError(exchange, 403, e.getMessage());
        } catch (EntityNotFoundException | EndpointNotFoundException e) {
            log.warn("404 Not Found on {} {}: {}", method, path, e.getMessage());
            sendError(exchange, 404, e.getMessage());
        } catch (ConflictException | UserAlreadyExistsException e) {
            sendError(exchange, 409, e.getMessage());
        } catch (BadRequestException | IllegalArgumentException | InvalidReferralCodeException e) {
            log.warn("400 Bad Request on {} {}: {}", method, path, e.getMessage());
            sendError(exchange, 400, e.getMessage());
        } catch (Exception e) {
            log.error("500 Internal Server Error on {} {}", method, path, e);
            sendError(exchange, 500, "Internal server error");
        }
    }

    protected abstract void handleRequest(HttpExchange exchange) throws Exception;

    protected <T> T readBody(HttpExchange exchange, Class<T> clazz) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            byte[] bytes = is.readAllBytes();
            if (bytes.length == 0) {
                throw new BadRequestException("Request body is empty");
            }
            try {
                T body = MAPPER.readValue(bytes, clazz);
                if (body == null) {
                    throw new BadRequestException("Request body must be a JSON object");
                }
                return body;
            } catch (MismatchedInputException e) {
                if (!e.getPath().isEmpty() && e.getTargetType() == String.class) {
                    throw new BadRequestException(e.getPath().get(0).getFieldName() + " must be a string");
                }
                throw new BadRequestException("Expected one JSON object with the documented fields");
            } catch (JsonProcessingException e) {
                log.warn("Invalid JSON: {}", e.getOriginalMessage());
                throw new BadRequestException("Invalid JSON format");
            }
        }
    }

    protected void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] response = MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, response.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response);
        }
    }

    protected void sendEmpty(HttpExchange exchange, int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, Map.of("error", message == null ? "Error" : message));
    }

    protected UUID requireAuthenticatedUser(HttpExchange exchange) {
        List<String> values = exchange.getRequestHeaders().get(USER_ID_HEADER);
        if (values == null || values.isEmpty()) {
            throw new UnauthorizedException("Missing X-User-Id header");
        }
        if (values.size() != 1) {
            throw new UnauthorizedException("Multiple X-User-Id headers");
        }

        String header = values.get(0).trim();
        if (header.isEmpty()) {
            throw new UnauthorizedException("Missing X-User-Id header");
        }

        if (!isValidUuid(header)) {
            throw new UnauthorizedException("Invalid X-User-Id format");
        }
        UUID userId = UUID.fromString(header);
        if (userDao.findById(userId).isEmpty()) {
            throw new UnauthorizedException("User not found for X-User-Id");
        }
        return userId;
    }

}
