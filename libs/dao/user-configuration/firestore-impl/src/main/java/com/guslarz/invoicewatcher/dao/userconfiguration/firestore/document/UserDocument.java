package com.guslarz.invoicewatcher.dao.userconfiguration.firestore.document;

import com.google.cloud.spring.data.datastore.core.mapping.Entity;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity(name = "mail-producer-users")
public class UserDocument {

  @Id private String id;

  private String name;

  private String ownerSubject;
  private Long configurationVersion;
  private String accountantAddress;
  private List<MailScanConfigDocument> scanConfigs;
}
