package com.guslarz.invoicewatcher.dao.userconfiguration.api.service;

import java.util.Optional;

/** Looks up the configured accountant e-mail address for an exact user name. */
public interface AccountantAddressDao {

  Optional<String> findAccountantAddress(String userName);
}
