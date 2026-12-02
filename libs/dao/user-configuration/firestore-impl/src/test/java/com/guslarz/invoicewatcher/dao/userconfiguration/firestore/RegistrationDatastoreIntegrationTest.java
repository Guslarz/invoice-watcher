package com.guslarz.invoicewatcher.dao.userconfiguration.firestore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.google.cloud.datastore.Datastore;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.FolderConfig;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.MailScanConfig;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.MailServer;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.User;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.AccountantAddressDao;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.ConfigurationConflictException;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.FolderConfigDaoService;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.GmailGrantDao;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.RegistrationDao;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.UserDaoService;
import com.guslarz.invoicewatcher.mailconnector.api.ScanPosition;
import com.guslarz.invoicewatcher.mailconnector.api.mailcredentials.GmailOauthCredentials;
import com.guslarz.invoicewatcher.secret.api.Secret;
import com.guslarz.invoicewatcher.secret.api.SecretFactory;
import com.guslarz.invoicewatcher.testing.testcontainers.SharedTestcontainers;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.gcloud.DatastoreEmulatorContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@ExtendWith(MockitoExtension.class)
class RegistrationDatastoreIntegrationTest {

  @Container private static DatastoreEmulatorContainer emulator = SharedTestcontainers.datastore();

  @Test
  @DisplayName(
      "REG-002 REG-006 REG-007 REG-015 USER-004 USER-005: Datastore registration and scanning share atomic"
          + " state")
  void preservesPositionsAndRejectsStaleWrites(@Mock SecretFactory factory) {
    // given
    when(factory.fromEncrypted(anyString()))
        .thenAnswer(call -> new EncryptedSecret(call.getArgument(0)));
    var uut =
        new ApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(UserConfigurationDaoFirestoreAutoConfiguration.class))
            .withBean(SecretFactory.class, () -> factory)
            // The DAO uses SDK project discovery, not Spring's GCP project property.
            .withSystemProperties("GOOGLE_CLOUD_PROJECT=" + emulator.getProjectId())
            .withPropertyValues(
                "invoice-watcher.user-configuration.dao.mode=firestore",
                "invoice-watcher.user-configuration.dao.firestore.host=http://"
                    + emulator.getEmulatorEndpoint());
    uut.run(context -> {
      assertThat(context).hasNotFailed();
      assertThat(context.getBean(Datastore.class).getOptions().getProjectId())
          .isEqualTo(emulator.getProjectId());
      var registration = context.getBean(RegistrationDao.class);
      var addresses = context.getBean(AccountantAddressDao.class);
      var positions = context.getBean(FolderConfigDaoService.class);
      final var grants = context.getBean(GmailGrantDao.class);
      String email = UUID.randomUUID() + "@example.com";
      String owner = "google|" + UUID.randomUUID();
      var credentials =
          new GmailOauthCredentials(
              email, "grant", new EncryptedSecret("encrypted-refresh"), 0, false);
      var source =
          User.builder()
              .name(email)
              .ownerSubject(owner)
              .configurationVersion(0L)
              .accountantAddress("accountant@example.com")
              .scanConfigs(
                  List.of(
                      new MailScanConfig(
                          new MailServer("imap.gmail.com", 993),
                          credentials,
                          List.of(FolderConfig.builder().name("INBOX").build()))))
              .build();
      // when
      var created = registration.create(source);
      var folder = created.scanConfigs().getFirst().folders().iterator().next();
      positions.updateScanPosition(folder, new ScanPosition(7, 42));
      var updated = registration.update(email, owner, 0, user -> user);
      // then
      assertThat(addresses.findAccountantAddress(email)).contains("accountant@example.com");
      assertThat(addresses.findAccountantAddress("other@example.com")).isEmpty();
      assertThat(updated.scanConfigs().getFirst().folders())
          .singleElement()
          .satisfies(f -> assertThat(f.lastUid()).isEqualTo(42));
      var scanner = context.getBean(UserDaoService.class);
      assertThat(scanner.findAll()).anySatisfy(u -> assertThat(u.name()).isEqualTo(email));
      assertThat(catchThrowable(() -> registration.update(email, owner, 0, user -> user)))
          .isInstanceOf(ConfigurationConflictException.class);
      assertThat(
              grants.updateGrant(
                  email, "grant", 0, credentials.toBuilder().reconnectRequired(true).build()))
          .isTrue();
      assertThat(grants.updateGrant(email, "grant", 0, credentials)).isFalse();
      assertThat(catchThrowable(() -> registration.find("changed-" + email, owner)))
          .isInstanceOf(ConfigurationConflictException.class);
      registration.delete(email, owner, 1);
      positions.updateScanPosition(folder, new ScanPosition(7, 43));
      assertThat(registration.find(email, owner)).isEmpty();
      assertThat(grants.updateGrant(email, "grant", 1, credentials)).isFalse();
      assertThat(addresses.findAccountantAddress(email)).isEmpty();
      scanner.upsertUserByName(source.toBuilder().accountantAddress(null).build());
      assertThat(addresses.findAccountantAddress(email)).isEmpty();
      scanner.upsertUserByName(source.toBuilder().accountantAddress("new@example.com").build());
      scanner.upsertUserByName(source.toBuilder().accountantAddress(null).build());
      assertThat(addresses.findAccountantAddress(email)).contains("new@example.com");
    });
  }

  private record EncryptedSecret(String encrypted) implements Secret {
    @Override
    public String getEncrypted() {
      return encrypted;
    }

    @Override
    public String getDecrypted() {
      throw new AssertionError("Unexpected decryption");
    }
  }
}
