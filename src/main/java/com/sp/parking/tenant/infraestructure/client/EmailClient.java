package com.sp.parking.tenant.infraestructure.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Envia correos con Resend (https://resend.com). La API key va en RESEND_API_KEY (nunca en el codigo).
 * El envio es en segundo plano: la respuesta al usuario no depende de Resend y tarda lo mismo
 * exista o no la cuenta (asi no se puede averiguar que correos estan registrados).
 */
@Slf4j
@Component
public class EmailClient {
  private static final ExecutorService SENDER = Executors.newSingleThreadExecutor(runnable -> {
    Thread thread = new Thread(runnable, "email-sender");
    thread.setDaemon(true);
    return thread;
  });

  private final RestClient restClient;
  private final String apiKey;
  private final String from;

  public EmailClient(
    @Value("${resend.api-key:}") String apiKey,
    @Value("${resend.from:SP Parqueaderos <no-reply@sp-parqueaderos.com>}") String from
  ) {
    SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
    timeouts.setConnectTimeout(5_000);
    timeouts.setReadTimeout(10_000);
    this.restClient = RestClient.builder().baseUrl("https://api.resend.com").requestFactory(timeouts).build();
    this.apiKey = apiKey == null ? "" : apiKey.trim();
    this.from = from;
  }

  public boolean isConfigured() {
    return !apiKey.isBlank();
  }

  public void sendAsync(String to, String subject, String html, String text) {
    if (!isConfigured()) {
      log.warn("RESEND_API_KEY no esta configurada: no se envio el correo '{}' a {}", subject, mask(to));
      return;
    }
    SENDER.submit(() -> {
      try {
        restClient.post().uri("/emails")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
          .contentType(MediaType.APPLICATION_JSON)
          .body(Map.of("from", from, "to", List.of(to), "subject", subject, "html", html, "text", text))
          .retrieve()
          .toBodilessEntity();
        log.info("Correo '{}' enviado a {}", subject, mask(to));
      } catch (Exception ex) {
        log.warn("No se pudo enviar el correo '{}' a {}: {}", subject, mask(to), ex.getMessage());
      }
    });
  }

  private static String mask(String email) {
    int at = email == null ? -1 : email.indexOf('@');
    return at <= 1 ? "***" : email.charAt(0) + "***" + email.substring(at);
  }
}
