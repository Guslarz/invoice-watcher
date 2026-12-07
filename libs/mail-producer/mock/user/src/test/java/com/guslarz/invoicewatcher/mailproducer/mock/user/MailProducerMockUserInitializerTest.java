package com.guslarz.invoicewatcher.mailproducer.mock.user;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.FolderConfig;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.MailServer;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.User;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.UserDaoService;
import com.guslarz.invoicewatcher.mailconnector.api.mailcredentials.BasicAuthMailCredentials;
import com.guslarz.invoicewatcher.secret.api.Secret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MailProducerMockUserInitializerTest {

  @Mock
  private Secret password;

  @Mock
  private UserDaoService userDaoService;

  private MailProducerMockUserInitializer uut;

  @BeforeEach
  void setUp() {
    uut = new MailProducerMockUserInitializer(
        new MailProducerMockUserProperties(true, "imap.example.com", 993, "jan@example.com",
            password, List.of("INBOX", "Invoices")),
        userDaoService
    );
  }

  @Test
  @DisplayName("USER-030: saves one mailbox with the configured server and credentials")
  void savesConfiguredMailbox() {
    // given
    ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);

    // when
    uut.run(new DefaultApplicationArguments());

    // then
    verify(userDaoService).upsertUserByName(user.capture());
    assertThat(user.getValue().name()).isEqualTo("jan@example.com");
    assertThat(user.getValue().scanConfigs()).singleElement().satisfies(mailbox -> {
      assertThat(mailbox.server()).isEqualTo(new MailServer("imap.example.com", 993));
      assertThat(mailbox.credentials())
          .isEqualTo(new BasicAuthMailCredentials("jan@example.com", password));
    });
  }

  @Test
  @DisplayName("USER-031: resets the mock user's folders to a UTC start date ten days back and no position")
  void resetsFoldersToStartDateWithoutPosition() {
    // given
    final ZonedDateTime tenDaysAgo = ZonedDateTime.now(ZoneOffset.UTC).minusDays(10);

    // when
    uut.run(new DefaultApplicationArguments());

    // then
    ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
    verify(userDaoService).upsertUserByName(user.capture());
    Collection<FolderConfig> folders = user.getValue().scanConfigs().getFirst().folders();
    assertThat(folders).extracting(FolderConfig::name).containsExactly("INBOX", "Invoices");
    assertThat(folders).allSatisfy(folder -> {
      assertThat(folder.startDate()).isCloseTo(tenDaysAgo, within(1, ChronoUnit.MINUTES));
      assertThat(folder.startDate().getZone()).isEqualTo(ZoneOffset.UTC);
      assertThat(folder.uidValidity()).isNull();
      assertThat(folder.lastUid()).isNull();
    });
  }
}
