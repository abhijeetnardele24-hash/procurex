import { apiFetch } from './client';

export type RatingTier =
  | 'EXEMPLARY'
  | 'PREFERRED'
  | 'SATISFACTORY'
  | 'CONDITIONAL'
  | 'UNSATISFACTORY';

export interface CreateReviewPayload {
  vendorId: string;
  reviewPeriod: string;
  timelinessScore: number;
  qualityScore: number;
  commercialScore: number;
  supportScore: number;
  complianceScore: number;
  internalNotes?: string;
  vendorFeedback?: string;
}

export interface VendorPerformanceReview {
  id: string;
  orgId: string;
  vendorId: string;
  vendorName: string;
  reviewPeriod: string;
  status: 'DRAFT' | 'PUBLISHED';
  timelinessScore: number;
  qualityScore: number;
  commercialScore: number;
  supportScore: number;
  complianceScore: number;
  overallScore: number;
  ratingTier: RatingTier;
  internalNotes?: string;
  vendorFeedback?: string;
  publishedAt?: string;
  reviewerName: string;
  createdAt: string;
  updatedAt: string;
}

export interface VendorScorecard {
  id: string;
  vendorId: string;
  vendorName: string;
  reviewPeriod: string;
  timelinessScore: number;
  qualityScore: number;
  commercialScore: number;
  supportScore: number;
  complianceScore: number;
  overallScore: number;
  ratingTier: RatingTier;
  vendorFeedback?: string;
  publishedAt?: string;
}

export interface VendorTrends {
  vendorId: string;
  vendorName: string;
  averageOverallScore: number;
  currentRatingTier: RatingTier;
  totalReviewsCount: number;
  historicalReviews: VendorScorecard[];
}

export const performanceApi = {
  createReview: async (vendorId: string, payload: CreateReviewPayload): Promise<VendorPerformanceReview> => {
    return apiFetch<VendorPerformanceReview>(`/api/v1/vendors/${vendorId}/reviews`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  publishReview: async (vendorId: string, reviewId: string): Promise<VendorPerformanceReview> => {
    return apiFetch<VendorPerformanceReview>(`/api/v1/vendors/${vendorId}/reviews/${reviewId}/publish`, {
      method: 'POST',
    });
  },

  getTrends: async (vendorId: string): Promise<VendorTrends> => {
    return apiFetch<VendorTrends>(`/api/v1/vendors/${vendorId}/trends`);
  },

  getMyScorecards: async (): Promise<VendorScorecard[]> => {
    return apiFetch<VendorScorecard[]>('/api/v1/vendors/me/scorecards');
  },

  listReviews: async (vendorId: string): Promise<VendorPerformanceReview[]> => {
    return apiFetch<VendorPerformanceReview[]>(`/api/v1/vendors/${vendorId}/reviews`);
  },
};
