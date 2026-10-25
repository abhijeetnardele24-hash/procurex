# ADR-005: Monetary Precision and Currency Baseline

## Status
Accepted

## Context
Commercial transactions require exact mathematical calculations without binary floating-point rounding errors (SRS Section 7, FR-REQ-004, FR-ORG-006).

## Decision
1. **Currency Baseline**:
   - The default base currency for the Phase 1 milestone is **INR (Indian Rupee)** (`currency = 'INR'`).
   - Every requisition explicitly records its transaction currency code (ISO 4217).
   - Foreign exchange conversions are deferred to Phase 2.
2. **Precision and Scale**:
   - Database: Monetary columns (`unit_price`, `line_total`, `estimated_total`) are stored as `NUMERIC(15, 2)`.
   - Database: Quantity columns are stored as `NUMERIC(12, 4)` to support fractional units of measure (e.g., kilograms, hours).
   - Application Layer: Java uses `java.math.BigDecimal` exclusively for monetary and quantity calculations. Binary `float` and `double` are forbidden in domain and DTO models.
   - Rounding Mode: `RoundingMode.HALF_UP`.
3. **Calculation Ownership**:
   - The backend server is authoritative for all line and header total calculations:
     $$\text{line\_total} = \text{round}(\text{quantity} \times \text{unit\_price}, 2)$$
     $$\text{estimated\_total} = \sum \text{line\_total}$$
   - Frontend calculates estimates for responsive preview, but the server recomputes and validates before persistence.

## Consequences
- **Positive**: Exact financial reconciliation, zero floating-point drift, full compliance with accounting requirements.
- **Negative**: DTO serialization must serialize `BigDecimal` cleanly as formatted strings or numeric JSON values without loss of precision.
