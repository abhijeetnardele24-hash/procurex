import { apiFetch } from './client';
import { DocumentAttachment, DocumentVersion } from '../types';

export const documentApi = {
  uploadDocument: (entityType: string, entityId: string, file: File) => {
    const formData = new FormData();
    formData.append('entityType', entityType);
    formData.append('entityId', entityId);
    formData.append('file', file);
    return apiFetch<DocumentAttachment>('/api/v1/documents', {
      method: 'POST',
      body: formData,
    });
  },

  replaceDocument: (documentId: string, file: File, changeSummary?: string) => {
    const formData = new FormData();
    formData.append('file', file);
    if (changeSummary) {
      formData.append('changeSummary', changeSummary);
    }
    return apiFetch<DocumentAttachment>(`/api/v1/documents/${documentId}/replace`, {
      method: 'POST',
      body: formData,
    });
  },

  getDocumentDetail: (documentId: string) =>
    apiFetch<{ document: DocumentAttachment; versions: DocumentVersion[] }>(`/api/v1/documents/${documentId}`),

  listDocuments: (entityType: string, entityId: string) =>
    apiFetch<DocumentAttachment[]>(`/api/v1/documents?entityType=${entityType}&entityId=${entityId}`),

  createDownloadToken: (documentId: string) =>
    apiFetch<{ token: string; documentId: string; expiresAt: string; downloadUrl: string }>(
      `/api/v1/documents/${documentId}/download-token`,
      { method: 'POST' }
    ),

  deleteDocument: (documentId: string) =>
    apiFetch<void>(`/api/v1/documents/${documentId}`, {
      method: 'DELETE',
    }),
};
