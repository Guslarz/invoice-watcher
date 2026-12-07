package com.guslarz.invoicewatcher.mailproducer.mock.user;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.FolderConfig;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.MailScanConfig;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.MailServer;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.User;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.UserDaoService;
import com.guslarz.invoicewatcher.mailconnector.api.mailcredentials.BasicAuthMailCredentials;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MailProducerMockUserInitializer implements ApplicationRunner {

  private final MailProducerMockUserProperties properties;
  private final UserDaoService userDaoService;

  @Override
  public void run(ApplicationArguments args) {
    String email = properties.email();
    ZonedDateTime startDate = ZonedDateTime.now(ZoneOffset.UTC).minusDays(10);
    List<FolderConfig> folders = properties.folders().stream()
        .map(folderName -> FolderConfig.builder()
            .name(folderName)
            .startDate(startDate)
            .build())
        .toList();
    MailScanConfig mailbox = MailScanConfig.builder()
        .server(new MailServer(properties.host(), properties.port()))
        .credentials(new BasicAuthMailCredentials(email, properties.password()))
        .folders(folders)
        .build();

    User user = User.builder()
        .name(email)
        .scanConfigs(List.of(mailbox))
        .build();
    userDaoService.upsertUserByName(user);
  }
}
