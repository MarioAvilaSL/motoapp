import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from './client';

export type PlanState = 'ok' | 'upcoming' | 'overdue' | 'inactive';

export interface Plan {
  id: string;
  motorcycleId: string;
  name: string;
  description: string | null;
  category: string;
  consumableType: string | null;
  everyKm: number | null;
  everyDays: number | null;
  dueOn: string | null;
  warnKm: number;
  warnDays: number;
  active: boolean;
  version: number;
}

export interface PlanStatus {
  planId: string;
  state: PlanState;
  reason: 'km' | 'days' | 'date' | null;
  baseKm: number;
  baseOn: string;
  baseRecordId: string | null;
  dueKm: number | null;
  dueOn: string | null;
  remainingKm: number | null;
  remainingDays: number | null;
}

export interface Part {
  id: string;
  recordId: string;
  kind: 'consumable' | 'part';
  brand: string | null;
  name: string;
  viscosity: string | null;
  oilType: 'mineral' | 'semi_synthetic' | 'synthetic' | null;
  quantity: number | null;
  unit: 'l' | 'ml' | 'unit' | null;
  cost: number | null;
}

export interface MaintenanceRecord {
  id: string;
  motorcycleId: string;
  planId: string | null;
  kind: 'initial' | 'routine' | 'consumable_change' | 'repair';
  performedOn: string;
  odometerKm: number;
  cost: number | null;
  problem: string | null;
  workDone: string | null;
  notes: string | null;
  version: number;
  parts: Part[];
}

export interface Overview {
  plans: Plan[];
  records: MaintenanceRecord[];
  status: PlanStatus[];
}

export type PlanPayload = Partial<Omit<Plan, 'id' | 'motorcycleId' | 'version'>> & { name: string };
export type PartPayload = Partial<Omit<Part, 'recordId' | 'id'>> & { id?: string; name: string };
export interface RecordPayload {
  planId?: string | null;
  kind?: MaintenanceRecord['kind'];
  performedOn: string;
  odometerKm: number;
  cost?: number | null;
  problem?: string | null;
  workDone?: string | null;
  notes?: string | null;
  parts?: PartPayload[];
}

export const CATEGORY_LABELS: Record<string, string> = {
  engine: 'Motor', brakes: 'Frenos', transmission: 'Transmisión', tires: 'Llantas',
  electrical: 'Eléctrico', suspension: 'Suspensión', body: 'Carrocería', other: 'Otro',
};
export const CONSUMABLE_LABELS: Record<string, string> = {
  oil: 'Aceite', oil_filter: 'Filtro de aceite', air_filter: 'Filtro de aire', spark_plug: 'Bujía', chain: 'Cadena',
  brake_pads: 'Pastillas de freno', brake_fluid: 'Líquido de frenos', coolant: 'Refrigerante', tire: 'Llanta',
  battery: 'Batería', other: 'Otro',
};
export const KIND_LABELS: Record<MaintenanceRecord['kind'], string> = {
  initial: 'Inicial', routine: 'Rutina', consumable_change: 'Cambio de consumible', repair: 'Reparación',
};
export const STATE_LABELS: Record<PlanState, string> = {
  ok: 'Al día', upcoming: 'Próximo', overdue: 'Vencido', inactive: 'Pausado',
};

/** Fecha de hoy en la zona horaria del navegador (YYYY-MM-DD), para que "vence hoy" sea el día de quien mira. */
export function localToday(now = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

const key = (motoId: string) => ['maintenance', motoId];

export function useMaintenance(motoId: string | undefined) {
  return useQuery({
    queryKey: key(motoId ?? ''),
    queryFn: () => api.request<Overview>(`/motorcycles/${motoId}/maintenance?today=${localToday()}`),
    enabled: Boolean(motoId),
    retry: false,
  });
}

/** Cualquier cambio de mantenimiento puede mover el km actual de la moto, así que también refresca las motos. */
function useRefresh(motoId: string) {
  const client = useQueryClient();
  return () => Promise.all([
    client.invalidateQueries({ queryKey: key(motoId) }),
    client.invalidateQueries({ queryKey: ['motorcycles'] }),
  ]);
}

export function useSavePlan(motoId: string, planId?: string) {
  const refresh = useRefresh(motoId);
  return useMutation({
    mutationFn: (payload: Partial<PlanPayload>) =>
      planId
        ? api.request<Plan>(`/maintenance-plans/${planId}`, { method: 'PATCH', body: payload })
        : api.request<Plan>(`/motorcycles/${motoId}/maintenance-plans`, { method: 'POST', body: payload }),
    onSuccess: refresh,
  });
}

export function useDeletePlan(motoId: string) {
  const refresh = useRefresh(motoId);
  return useMutation({
    mutationFn: (id: string) => api.request<void>(`/maintenance-plans/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
  });
}

export function useSaveRecord(motoId: string, recordId?: string) {
  const refresh = useRefresh(motoId);
  return useMutation({
    mutationFn: (payload: RecordPayload) =>
      recordId
        ? api.request<MaintenanceRecord>(`/maintenance-records/${recordId}`, { method: 'PATCH', body: payload })
        : api.request<MaintenanceRecord>(`/motorcycles/${motoId}/maintenance-records`, { method: 'POST', body: payload }),
    onSuccess: refresh,
  });
}

export function useDeleteRecord(motoId: string) {
  const refresh = useRefresh(motoId);
  return useMutation({
    mutationFn: (id: string) => api.request<void>(`/maintenance-records/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
  });
}
