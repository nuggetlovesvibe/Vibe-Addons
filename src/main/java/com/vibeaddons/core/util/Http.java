package com.vibeaddons.core.util;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * One HTTP client for the whole mod. Each HttpClient keeps its own connection pool and selector thread, so sharing
 * one avoids a pile of idle threads and lets requests to the same host reuse connections.
 */
public final class Http {
   public static final HttpClient CLIENT = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(10))
      .followRedirects(HttpClient.Redirect.NORMAL)
      .build();

   private Http() {
   }
}
