package dev.colbster937.jflared;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import org.json.JSONObject;

@SuppressWarnings({ "FinalPrivateMethod" })
public final class Cloudflared {
  private static final String CLOUDFLARED_GITHUB = "cloudflare/cloudflared";
  private static final String DOWNLOAD = "cloudflared-" + getPlatformIdentifier(true);
  private static final Path CACHE_DIR = Paths.get("./.cache");
  private static final Path EXECUTABLE = CACHE_DIR.resolve("cloudflared-" + getPlatformIdentifier(false));

  public static final void download(final String version) throws IOException {
    final URL url = URI.create("https://github.com/" + CLOUDFLARED_GITHUB + "/releases/download/" + version + "/" + DOWNLOAD).toURL();
    final HttpURLConnection conn = (HttpURLConnection) url.openConnection();
    conn.setRequestMethod("GET");

    final Path path = CACHE_DIR.resolve(DOWNLOAD);
    Files.createDirectories(CACHE_DIR);
    try (final InputStream in = conn.getInputStream()) {
      Files.copy(in, path, StandardCopyOption.REPLACE_EXISTING);
    }

    final String str = path.toString();
    if (str.endsWith(".tgz")) {
      tar(str);
    } else {
      path.toFile().setExecutable(true);
    }
  }

  public static final void download() {
    try {
      final URL url = URI.create("https://api.github.com/repos/" + CLOUDFLARED_GITHUB + "/releases/latest").toURL();
      final HttpURLConnection conn = (HttpURLConnection) url.openConnection();
      conn.setRequestMethod("GET");

      final String res;
      try (final BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
        final StringBuilder sb = new StringBuilder();

        String line;
        while ((line = reader.readLine()) != null) {
          sb.append(line);
        }

        res = sb.toString();
      }

      conn.disconnect();

      final JSONObject json = new JSONObject(res);
      final String name = json.getString("tag_name");

      if (name != null) {
        download(name);
      } else {
        throw new NullPointerException();
      }
    } catch (final IOException ex) {
      throw new RuntimeException(ex);
    }
  }

  public static final Process start(final String token, final String... args) throws IOException {
    if (Files.exists(EXECUTABLE)) {
      EXECUTABLE.toFile().setExecutable(true);

      final String[] base = new String[] {
        EXECUTABLE.toAbsolutePath().toString(),
        "tunnel",
        "--no-autoupdate",
        "--logfile", CACHE_DIR.resolve("cloudflared.log").toAbsolutePath().toString(),
        "run",
        "--token", token
      };

      final String[] cmd = new String[base.length + args.length];
      System.arraycopy(base, 0, cmd, 0, base.length);
      System.arraycopy(args, 0, cmd, base.length, args.length);

      System.out.println(java.util.Arrays.toString(cmd));

      return exec(cmd);
    } else {
      Cloudflared.download();
      return start(token, args);
    }
  }

  private static final void tar(final String file) throws IOException {
    final Process proc = exec("tar", "-xzf", file, "-C", "./.cache");

    try {
      if (proc.waitFor() != 0) {
        throw new IOException();
      }
    } catch (final InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IOException(ex);
    }

    final Path a = Paths.get("./.cache/cloudflared");
    final Path b = Paths.get(file.substring(0, file.length() - 4));

    Files.move(a, b, StandardCopyOption.REPLACE_EXISTING);
    Files.deleteIfExists(Paths.get(file));

    b.toFile().setExecutable(true);
  }

  private static final Process exec(final String ...cmd) throws IOException {
    return new ProcessBuilder(cmd).start();
  }

  private static final String getPlatformIdentifier(final boolean bool) {
    String os = System.getProperty("os.name").toLowerCase();
    String arch = System.getProperty("os.arch").toLowerCase();
    String ext = "";

    if (os.contains("win")) {
      os = "windows";
      ext = ".exe";
    } else if (os.contains("mac") || os.contains("darwin")) {
      os = "darwin";
      if (bool) {
        ext = ".tgz";
      }
    } else if (os.contains("linux")) {
      os = "linux";
    } else {
      throw new UnsupportedOperationException();
    }

    if (arch.contains("aarch64") || arch.contains("arm64")) {
      arch = "arm64";
    } else if (arch.contains("armhf")) {
      arch = "armhf";
    } else if (arch.contains("arm")) {
      arch = "arm";
    } else if (arch.contains("64")) {
      arch = "amd64";
    } else if (arch.contains("86")) {
      arch = "386";
    } else {
      throw new UnsupportedOperationException();
    }

    return os + "-" + arch + ext;
  }
}
