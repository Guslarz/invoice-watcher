package com.guslarz.invoicewatcher.secret.helper.app.subcommand;

import com.guslarz.invoicewatcher.secret.helper.app.util.CommandUtil;
import com.guslarz.invoicewatcher.util.aes.AesUtil;
import picocli.CommandLine.Command;

import javax.crypto.SecretKey;
import java.util.Scanner;

@Command(
    name = "decrypt",
    description = "Asks for the key and an encrypted value and prints the original value.",
    mixinStandardHelpOptions = true
)
public class DecryptCommand implements Runnable {

  @Override
  public void run() {
    try (Scanner scanner = new Scanner(System.in)) {
      String encodedKey = CommandUtil.promptForLine(scanner, "Enter encryption key");
      String input = CommandUtil.promptForLine(scanner, "Enter input for decryption");
      SecretKey secretKey = AesUtil.decodeSecretKey(encodedKey);
      String result = AesUtil.decrypt(input, secretKey);
      IO.println(result);
    }
  }
}
