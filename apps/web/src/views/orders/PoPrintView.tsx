import React, { useState, useEffect, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import { poApi, PrintablePoData } from '../../api/poApi';
import { ArrowLeft, Printer } from 'lucide-react';

export const PoPrintView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const [data, setData] = useState<PrintablePoData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadPrintable = useCallback(async () => {
    if (!id) return;
    try {
      setLoading(true);
      setError(null);
      const res = await poApi.getPrintable(id);
      setData(res);
    } catch (err: any) {
      setError(err?.message || 'Failed to render printable document');
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    loadPrintable();
  }, [loadPrintable]);

  if (loading) {
    return (
      <div className="p-5 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Generating formal printable document...</p>
      </div>
    );
  }

  if (error || !data) {
    return (
      <div className="container py-4">
        <div className="alert alert-danger d-flex flex-wrap align-items-center justify-content-between gap-2" role="alert">
          <span>{error || 'Unable to print order'}</span>
          <button type="button" className="btn btn-sm btn-secondary" onClick={loadPrintable}>
            Retry
          </button>
        </div>
        <Link to="/orders" className="btn btn-secondary">
          Back to Orders
        </Link>
      </div>
    );
  }

  return (
    <div>
      {/* Top action toolbar (hidden during print via media query) */}
      <div
        className="d-print-none bg-dark text-white py-2 px-4 d-flex justify-content-between align-items-center"
        style={{ position: 'sticky', top: 0, zIndex: 100 }}
      >
        <Link
          to={`/orders/${id}`}
          className="btn btn-outline-light btn-sm d-flex align-items-center gap-1"
        >
          <ArrowLeft size={16} /> Return to Order
        </Link>
        <div className="d-flex align-items-center gap-3">
          <span className="small text-light">Print Preview: {data.order.poNumber}</span>
          <button
            type="button"
            className="btn btn-primary btn-sm d-flex align-items-center gap-1"
            onClick={() => window.print()}
          >
            <Printer size={16} /> Print / Save PDF
          </button>
        </div>
      </div>

      {/* Rendered HTML document */}
      <div
        className="p-4"
        dangerouslySetInnerHTML={{ __html: data.renderedHtml }}
      />
    </div>
  );
};
