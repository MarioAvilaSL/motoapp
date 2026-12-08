import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from './client';

export interface Motorcycle {
  id: string;
  name: string;
  brand: string;
  model: string;
  year: number | null;
  engineCc: number | null;
  plate: string | null;
  acquiredOn: string | null;
  initialKm: number;
  currentKm: number;
  recommendedOil: string | null;
  oilCapacityL: number | null;
  notes: string | null;
  version: number;
}

/** Campos que el formulario envía (la API usa los mismos nombres). */
export type MotorcyclePayload = Omit<Motorcycle, 'id' | 'version'>;

const KEY = ['motorcycles'];

export function useMotorcycles() {
  return useQuery({
    queryKey: KEY,
    queryFn: async () => (await api.request<{ motorcycles: Motorcycle[] }>('/motorcycles')).motorcycles,
  });
}

export function useMotorcycle(id: string | undefined) {
  return useQuery({
    queryKey: [...KEY, id],
    queryFn: () => api.request<Motorcycle>(`/motorcycles/${id}`),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useCreateMotorcycle() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (payload: MotorcyclePayload) => api.request<Motorcycle>('/motorcycles', { method: 'POST', body: payload }),
    onSuccess: () => client.invalidateQueries({ queryKey: KEY }),
  });
}

export function useUpdateMotorcycle(id: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (payload: MotorcyclePayload & { version: number }) =>
      api.request<Motorcycle>(`/motorcycles/${id}`, { method: 'PATCH', body: payload }),
    onSuccess: () => client.invalidateQueries({ queryKey: KEY }),
  });
}

export function useDeleteMotorcycle() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => api.request<void>(`/motorcycles/${id}`, { method: 'DELETE' }),
    onSuccess: () => client.invalidateQueries({ queryKey: KEY }),
  });
}
