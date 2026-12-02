package com.guslarz.invoicewatcher.dao.userconfiguration.firestore.service;

import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.FolderConfig;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.entity.user.User;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.AccountantAddressDao;
import com.guslarz.invoicewatcher.dao.userconfiguration.api.service.UserDaoService;
import com.guslarz.invoicewatcher.dao.userconfiguration.firestore.document.FolderConfigDocument;
import com.guslarz.invoicewatcher.dao.userconfiguration.firestore.document.UserDocument;
import com.guslarz.invoicewatcher.dao.userconfiguration.firestore.mapper.FirestoreMapper;
import com.guslarz.invoicewatcher.dao.userconfiguration.firestore.repository.FolderConfigDocumentRepository;
import com.guslarz.invoicewatcher.dao.userconfiguration.firestore.repository.UserDocumentRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.StreamSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserDaoServiceFirestoreImpl implements UserDaoService, AccountantAddressDao {

  private final UserDocumentRepository userRepository;
  private final FolderConfigDocumentRepository folderRepository;
  private final FirestoreMapper mapper;

  @Override
  public List<User> findAll() {
    List<FolderConfigDocument> allFolders =
        StreamSupport.stream(folderRepository.findAll().spliterator(), false).toList();

    return StreamSupport.stream(userRepository.findAll().spliterator(), false)
        .map(userDoc -> mapper.toUser(userDoc, allFolders))
        .toList();
  }

  @Override
  public Optional<String> findAccountantAddress(String userName) {
    return userRepository.findById(userName).map(UserDocument::getAccountantAddress);
  }

  @Override
  public void upsertUserByName(User user) {
    Optional<UserDocument> existing = userRepository.findById(user.name());
    String accountantAddress = Optional.ofNullable(user.accountantAddress())
        .or(() -> existing.map(UserDocument::getAccountantAddress))
        .orElse(null);
    existing.ifPresent(this::deleteUser);

    User userWithFolderIds = assignFolderIds(user, accountantAddress);
    saveFolders(userWithFolderIds);

    UserDocument doc = mapper.toUserDocument(userWithFolderIds);
    userRepository.save(doc);
  }

  private void deleteUser(UserDocument existing) {
    if (existing.getScanConfigs() != null) {
      for (var scanConfig : existing.getScanConfigs()) {
        if (scanConfig.getFolderIds() != null) {
          folderRepository.deleteAllById(scanConfig.getFolderIds());
        }
      }
    }
    userRepository.delete(existing);
  }

  private User assignFolderIds(User user, String accountantAddress) {
    return User.builder()
        .id(user.id())
        .name(user.name())
        .accountantAddress(accountantAddress)
        .scanConfigs(
            user.scanConfigs().stream()
                .map(
                    scanConfig ->
                        scanConfig.toBuilder()
                            .folders(
                                scanConfig.folders().stream()
                                    .map(
                                        folder ->
                                            folder.id() != null
                                                ? folder
                                                : folder.toBuilder()
                                                    .id(UUID.randomUUID().toString())
                                                    .build())
                                    .toList())
                            .build())
                .toList())
        .build();
  }

  private void saveFolders(User user) {
    for (var scanConfig : user.scanConfigs()) {
      for (FolderConfig folder : scanConfig.folders()) {
        FolderConfigDocument doc = mapper.toFolderConfigDocument(folder);
        folderRepository.save(doc);
      }
    }
  }
}
