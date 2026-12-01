package com.cryptoswap.venue.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

// The Venue's credentials are held by venue-service only (ADR-0008): neither the contract nor the
// client names a key, secret, token, password or credential.
class NoVenueCredentialsTest {

  private static final Pattern CREDENTIAL = Pattern.compile("(?i)key|secret|token|password|credential|binance");

  @Test
  void shouldNameNoCredentialInTheContractOrTheClient() throws Exception {
    // given
    var classes = new ArrayList<Class<?>>();
    classes.addAll(classesBeside(VenueQuoteResponse.class));
    classes.addAll(classesBeside(VenueServiceClient.class));

    // when
    var names = classes.stream()
      .flatMap(type -> Stream.of(
        Stream.of(type.getSimpleName()),
        Stream.of(type.getDeclaredFields()).map(Field::getName),
        Stream.of(type.getDeclaredMethods()).map(Method::getName),
        Stream.of(type.getDeclaredFields()).filter(field -> field.getType() == String.class)
          .filter(field -> java.lang.reflect.Modifier.isStatic(field.getModifiers()))
          .map(NoVenueCredentialsTest::valueOf))
        .flatMap(stream -> stream))
      .toList();

    // then
    assertThat(classes).hasSizeGreaterThan(5);
    assertThat(names).noneMatch(name -> CREDENTIAL.matcher(name).find());
  }

  private static String valueOf(Field field) {
    try {
      field.setAccessible(true);
      return String.valueOf(field.get(null));
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }

  // The classes of the anchor's package, read from its jar or its classes directory.
  private static List<Class<?>> classesBeside(Class<?> anchor) throws IOException, URISyntaxException {
    var location = Path.of(anchor.getProtectionDomain().getCodeSource().getLocation().toURI());
    var packagePath = anchor.getPackageName().replace('.', '/');
    if (Files.isDirectory(location)) {
      return classesIn(location.resolve(packagePath), anchor.getPackageName());
    }
    try (var archive = FileSystems.newFileSystem(location)) {
      return classesIn(archive.getPath(packagePath), anchor.getPackageName());
    }
  }

  private static List<Class<?>> classesIn(Path directory, String packageName) throws IOException {
    try (var files = Files.list(directory)) {
      return files.map(file -> file.getFileName().toString())
        .filter(name -> name.endsWith(".class") && !name.equals("package-info.class"))
        .<Class<?>>map(name -> load(packageName + "." + name.substring(0, name.length() - ".class".length())))
        .toList();
    }
  }

  private static Class<?> load(String name) {
    try {
      return Class.forName(name);
    } catch (ClassNotFoundException e) {
      throw new IllegalStateException(e);
    }
  }
}
