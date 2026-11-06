package com.procurex.organization.service;

import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.repository.NumberingSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.UUID;

@Service
public class NumberingSequenceService {

    private final NumberingSequenceRepository sequenceRepository;

    public NumberingSequenceService(NumberingSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    @Transactional
    public String nextFormattedNumber(UUID organizationId, String sequenceType) {
        NumberingSequence sequence = sequenceRepository
                .findByOrganizationIdAndSequenceTypeForUpdate(organizationId, sequenceType)
                .orElseGet(() -> {
                    String defaultPrefix = switch (sequenceType) {
                        case "REQUISITION" -> "REQ-";
                        case "VENDOR" -> "VEN-";
                        case "PURCHASE_ORDER" -> "PO-";
                        case "RFQ" -> "RFQ-";
                        case "QUOTATION" -> "QUO-";
                        case "RECEIPT" -> "REC-";
                        default -> "DOC-";
                    };
                    NumberingSequence newSeq = new NumberingSequence(organizationId, sequenceType, defaultPrefix);
                    newSeq.setPaddingZeros(5);
                    newSeq.setFiscalYear(Year.now().getValue());
                    return sequenceRepository.save(newSeq);
                });

        long nextVal = sequence.getCurrentNumber() + 1;
        sequence.setCurrentNumber(nextVal);
        sequenceRepository.save(sequence);

        int currentYear = Year.now().getValue();
        String formatPattern = "%0" + sequence.getPaddingZeros() + "d";
        String paddedNum = String.format(formatPattern, nextVal);

        if ("REQUISITION".equalsIgnoreCase(sequenceType) || "PURCHASE_ORDER".equalsIgnoreCase(sequenceType) || "RFQ".equalsIgnoreCase(sequenceType) || "QUOTATION".equalsIgnoreCase(sequenceType) || "RECEIPT".equalsIgnoreCase(sequenceType)) {
            return sequence.getPrefix() + currentYear + "-" + paddedNum;
        } else {
            return sequence.getPrefix() + paddedNum;
        }
    }
}
