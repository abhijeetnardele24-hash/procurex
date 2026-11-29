package com.procurex.evaluation.repository;

import com.procurex.evaluation.domain.CurrencyExchangeRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CurrencyExchangeRateRepository extends JpaRepository<CurrencyExchangeRate, UUID> {
    Optional<CurrencyExchangeRate> findFirstByOrganizationIdAndFromCurrencyAndToCurrencyOrderByEffectiveDateDesc(
            UUID organizationId, String fromCurrency, String toCurrency);
}
