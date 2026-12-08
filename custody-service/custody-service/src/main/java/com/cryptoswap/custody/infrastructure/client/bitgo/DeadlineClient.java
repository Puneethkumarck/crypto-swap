package com.cryptoswap.custody.infrastructure.client.bitgo;

import feign.Client;
import feign.Request;
import feign.Response;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

class DeadlineClient implements Client {

  private final Client delegate;

  DeadlineClient(Client delegate) {
    this.delegate = delegate;
  }

  @Override
  public Response execute(Request request, Request.Options options) throws IOException {
    var limit = Duration.ofMillis(options.connectTimeoutMillis()).plusMillis(options.readTimeoutMillis());
    var call = new FutureTask<>(() -> callAndRead(request, neverFollowingRedirects(options)));
    Thread.ofVirtual().name("bitgo-call").start(call);
    try {
      return call.get(limit.toNanos(), TimeUnit.NANOSECONDS);
    } catch (TimeoutException e) {
      call.cancel(true);
      throw new HttpTimeoutException("the call was not answered within the connect and read timeouts");
    } catch (InterruptedException e) {
      call.cancel(true);
      Thread.currentThread().interrupt();
      throw new IOException(e);
    } catch (ExecutionException e) {
      var failure = e.getCause();
      if (failure instanceof IOException io) {
        throw io;
      }
      if (failure instanceof RuntimeException runtime) {
        throw runtime;
      }
      if (failure instanceof Error error) {
        throw error;
      }
      throw new IOException(failure);
    }
  }

  private Response callAndRead(Request request, Request.Options options) throws IOException {
    try (var response = delegate.execute(request, options)) {
      if (response.body() == null) {
        return response;
      }
      return response.toBuilder().body(readAll(response.body().asInputStream())).build();
    }
  }

  private static byte[] readAll(InputStream body) throws IOException {
    try (body) {
      return body.readAllBytes();
    }
  }

  private static Request.Options neverFollowingRedirects(Request.Options options) {
    return new Request.Options(options.connectTimeoutMillis(), TimeUnit.MILLISECONDS, options.readTimeoutMillis(),
      TimeUnit.MILLISECONDS, false);
  }
}
