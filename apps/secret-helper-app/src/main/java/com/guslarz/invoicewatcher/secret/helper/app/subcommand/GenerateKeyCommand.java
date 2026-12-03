package com.guslarz.invoicewatcher.secret.helper.app.subcommand;

import com.guslarz.invoicewatcher.util.aes.AesUtil;
import picocli.CommandLine.Command;

import javax.crypto.SecretKey;

@Command(
    name = "generate-key",
    description = "Prints a new random Base64-encoded AES-256 key.",
    mixinStandardHelpOptions = true
)
public class GenerateKeyCommand implements Runnable {

  private static final int KEY_LENGTH = 32;

  @Override
  public void run() {
    IO.println(AesUtil.encodeSecretKey(generateSecretKey()));
  }

  private SecretKey generateSecretKey() {
    byte[] key = new byte[KEY_LENGTH];
    AesUtil.fillRandomBytes(key);
    return AesUtil.toSecretKey(key);
  }
}
