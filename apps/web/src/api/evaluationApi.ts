import { apiFetch } from './client';
import { QuotationStatus } from './quotationApi';
import { RfqStatus } from './rfqApi';

export type AwardType = 'FULL_AWARD' | 'PARTIAL_AWARD' | 'NO_AWARD';

export interface EvaluationScoreInput {
  quotationId: string;
  technicalScore: number;
  commercialScore: number;
  deliveryScore: number;
  qualityScore: number;
  evaluatorComments?: string;
}

export interface EvaluationScoreResponse {
  id: string;
  quotationId: string;
  quotationNumber: string;
  vendorName: string;
  evaluatorId: string;
  evaluatorName: string;
  technicalScore: number;
  commercialScore: number;
  deliveryScore: number;
  qualityScore: number;
  compositeScore: number;
  evaluatorComments?: string;
  updatedAt: string;
}

export interface VendorLineQuote {
  quotationId: string;
  vendorName: string;
  unitPrice: number;
  normalizedUnitPrice: number;
  lineTotal: number;
  normalizedLineTotal: number;
  leadTimeDays?: number;
  partNumber?: string;
  manufacturer?: string;
  notes?: string;
}

export interface QuotationComparisonLine {
  rfqLineId: string;
  lineNumber: number;
  description: string;
  quantity: number;
  unitOfMeasure: string;
  targetUnitPrice?: number;
  vendorQuotes: Record<string, VendorLineQuote>;
}

export interface BidSummaryComparison {
  quotationId: string;
  vendorId: string;
  vendorName: string;
  quotationNumber: string;
  bidCurrency: string;
  rawTotalAmount: number;
  normalizedTotalAmount: number;
  exchangeRateUsed: number;
  compositeScore: number;
  status: QuotationStatus;
  isLowestPrice: boolean;
  rank: number;
}

export interface QuotationComparisonMatrix {
  rfqId: string;
  rfqNumber: string;
  title: string;
  baseCurrency: string;
  status: RfqStatus;
  bids: BidSummaryComparison[];
  lines: QuotationComparisonLine[];
}

export interface AwardPayload {
  awardType: AwardType;
  quotationId?: string;
  decisionRationale: string;
  nonLowestJustification?: string;
}

export interface AwardResponse {
  id: string;
  rfqId: string;
  rfqNumber: string;
  quotationId?: string;
  quotationNumber?: string;
  vendorId?: string;
  vendorName?: string;
  awardType: AwardType;
  awardedAmount?: number;
  currency: string;
  isLowestPrice: boolean;
  nonLowestJustification?: string;
  decisionRationale: string;
  authorizedByName: string;
  authorizedAt: string;
}

export const evaluationApi = {
  getMatrix: async (rfqId: string): Promise<QuotationComparisonMatrix> => {
    return apiFetch<QuotationComparisonMatrix>(`/api/v1/rfqs/${rfqId}/evaluation-matrix`);
  },

  scoreQuotation: async (rfqId: string, input: EvaluationScoreInput): Promise<EvaluationScoreResponse> => {
    return apiFetch<EvaluationScoreResponse>(`/api/v1/rfqs/${rfqId}/evaluations`, {
      method: 'POST',
      body: JSON.stringify(input),
    });
  },

  authorizeAward: async (rfqId: string, payload: AwardPayload): Promise<AwardResponse> => {
    return apiFetch<AwardResponse>(`/api/v1/rfqs/${rfqId}/award`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getAward: async (rfqId: string): Promise<AwardResponse | null> => {
    const res = await apiFetch<AwardResponse | null>(`/api/v1/rfqs/${rfqId}/award`);
    if (res && (res as any).id) {
      return res;
    }
    return null;
  },
};
