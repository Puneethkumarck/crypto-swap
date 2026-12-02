package com.cryptoswap.custody.test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

// A local HTTP server that answers every request with a status and headers promising a body, sends
// one byte of it, and then holds the connection open without sending the rest. WireMock cannot
// stall a body after its headers.
public final class StalledBodyServer implements AutoCloseable {

  private static final byte[] HEADERS_AND_ONE_BYTE = String.join("\r\n",
    "HTTP/1.1 200 OK", "Content-Type: application/json", "Content-Length: 100", "", "{")
    .getBytes(StandardCharsets.US_ASCII);

  private final ServerSocket server;
  private final AtomicInteger requests = new AtomicInteger();
  private final List<Socket> connections = new CopyOnWriteArrayList<>();

  private StalledBodyServer(ServerSocket server) {
    this.server = server;
  }

  public static StalledBodyServer start() {
    try {
      var stalled = new StalledBodyServer(new ServerSocket(0));
      Thread.ofVirtual().start(stalled::accept);
      return stalled;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public String url() {
    return "http://localhost:" + server.getLocalPort();
  }

  // The requests whose headers reached the server.
  public int requests() {
    return requests.get();
  }

  @Override
  public void close() throws IOException {
    server.close();
    for (var connection : connections) {
      connection.close();
    }
  }

  private void accept() {
    while (!server.isClosed()) {
      try {
        var connection = server.accept();
        connections.add(connection);
        Thread.ofVirtual().start(() -> answer(connection));
      } catch (IOException closed) {
        return;
      }
    }
  }

  private void answer(Socket connection) {
    try {
      skipRequestHeaders(connection.getInputStream());
      requests.incrementAndGet();
      var out = connection.getOutputStream();
      out.write(HEADERS_AND_ONE_BYTE);
      out.flush();
      // Holds the connection until the client or close() ends it.
      while (connection.getInputStream().read() >= 0) {
        // discard
      }
    } catch (IOException closed) {
      // the client or close() ended the connection
    }
  }

  private static void skipRequestHeaders(InputStream in) throws IOException {
    var matched = 0;
    var end = new byte[]{'\r', '\n', '\r', '\n'};
    int next;
    while (matched < end.length && (next = in.read()) >= 0) {
      matched = next == end[matched] ? matched + 1 : (next == '\r' ? 1 : 0);
    }
  }
}
