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

// Ends a whole call, the answer's body included, within the client's connect and read timeouts
// counted from its start. The JDK client's request timeout (Http2Client's read timeout) stops when
// the headers arrive, and Feign reads the body afterwards with no limit; HttpURLConnection timed
// every read. So the body is read here, on a virtual thread the caller waits for, and handed to
// Feign whole. The call itself runs on the caller's thread, so its failures, a refused connection
// among them, surface unchanged.
class DeadlineClient implements Client {

  private final Client delegate;

  DeadlineClient(Client delegate) {
    this.delegate = delegate;
  }

  @Override
  public Response execute(Request request, Request.Options options) throws IOException {
    var deadline = System.nanoTime()
      + Duration.ofMillis(options.connectTimeoutMillis()).plusMillis(options.readTimeoutMillis()).toNanos();
    var response = delegate.execute(request, options);
    if (response.body() == null) {
      return response;
    }
    try (response) {
      var body = response.body().asInputStream();
      var read = new FutureTask<>(() -> readAll(body));
      Thread.ofVirtual().name("bitgo-body").start(read);
      try {
        var bytes = read.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        return response.toBuilder().body(bytes).build();
      } catch (TimeoutException e) {
        read.cancel(true);
        body.close();
        throw new HttpTimeoutException("the answer's body was not read within the connect and read timeouts");
      } catch (InterruptedException e) {
        read.cancel(true);
        body.close();
        Thread.currentThread().interrupt();
        throw new IOException(e);
      } catch (ExecutionException e) {
        throw e.getCause() instanceof IOException failure ? failure : new IOException(e.getCause());
      }
    }
  }

  private static byte[] readAll(InputStream body) throws IOException {
    try (body) {
      return body.readAllBytes();
    }
  }
}
