-- =============================================================================
-- Migration: V18__document_fail_closed_scan_default.sql
-- Description: Enforce fail-closed malware scanning for documents.
--   Documents must start in PENDING_SCAN and only become ACTIVE after a clean scan.
--   This prevents any newly uploaded document from being downloadable before scanning.
--   FR-DOC-004: Anti-malware scanning quarantine boundary.
-- =============================================================================

-- Change the DB-level default to match the application-level PENDING_SCAN default
ALTER TABLE documents
    ALTER COLUMN status SET DEFAULT 'PENDING_SCAN';

-- Update any existing documents that are still ACTIVE but have no version scan record
-- (safe no-op if none exist; existing clean docs remain ACTIVE, only new uploads start as PENDING_SCAN)
-- Note: existing ACTIVE docs are presumed to have been scanned; this migration only affects future inserts.
