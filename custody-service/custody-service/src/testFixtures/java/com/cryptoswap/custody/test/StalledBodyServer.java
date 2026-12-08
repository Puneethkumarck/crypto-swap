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

public final class StalledBodyServer implements AutoCloseable {

  private static final byte[] HEADERS_AND_ONE_BYTE = String.join("\r\n",
    "HTTP/1.1 200 OK", "Content-Type: application/json", "Content-Length: 100", "", "{")
    .getBytes(StandardCharsets.US_ASCII);

  private static final byte[] GZIP_HEADERS = String.join("\r\n",
    "HTTP/1.1 200 OK", "Content-Type: application/json", "Content-Encoding: gzip", "Content-Length: 100", "", "")
    .getBytes(StandardCharsets.US_ASCII);

  private final ServerSocket server;
  private final byte[] answer;
  private final AtomicInteger requests = new AtomicInteger();
  private final List<Socket> connections = new CopyOnWriteArrayList<>();

  private StalledBodyServer(ServerSocket server, byte[] answer) {
    this.server = server;
    this.answer = answer;
  }

  public static StalledBodyServer start() {
    return start(HEADERS_AND_ONE_BYTE);
  }

  public static StalledBodyServer startGzipped() {
    return start(GZIP_HEADERS);
  }

  private static StalledBodyServer start(byte[] answer) {
    try {
      var stalled = new StalledBodyServer(new ServerSocket(0), answer);
      Thread.ofVirtual().start(stalled::accept);
      return stalled;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public String url() {
    return "http://localhost:" + server.getLocalPort();
  }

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

  // The client or close() ending the connection is how a stalled answer ends, so there is nothing to handle.
  @SuppressWarnings("EmptyCatch")
  private void answer(Socket connection) {
    try {
      skipRequestHeaders(connection.getInputStream());
      requests.incrementAndGet();
      var out = connection.getOutputStream();
      out.write(answer);
      out.flush();
      while (connection.getInputStream().read() >= 0) {
      }
    } catch (IOException closed) {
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
