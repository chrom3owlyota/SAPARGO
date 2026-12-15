import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { hasTranslation, localName, useLanguage } from '../i18n';
import { Field, State } from './ui';

export type EditableCatalog = 'ANIMAL_TYPE' | 'PARCEL_CATEGORY' | 'VEHICLE_TYPE' | 'SERVICE_CATEGORY';
export type CatalogUsage = 'PASSENGER' | 'CARGO' | 'ANIMALS';
export interface CatalogItem {
    code: string;
    nameRu: string;
    nameKy: string;
    active?: boolean;
    appliesTo?: string[];
    maxPassengers?: number | null;
}
export const DEFAULT_MAX_PASSENGERS = 8;
export function passengerLimit(items: CatalogItem[] | undefined, code: string) {
    return items?.find((item) => item.code === code)?.maxPassengers ?? DEFAULT_MAX_PASSENGERS;
}
const labelKeys: Record<EditableCatalog, string> = {
    ANIMAL_TYPE: 'animalType',
    PARCEL_CATEGORY: 'parcelCategory',
    VEHICLE_TYPE: 'vehicleType',
    SERVICE_CATEGORY: 'serviceCategory',
};
const legacyCargoVehicles = ['PORTER', 'GAZELLE', 'TRUCK'];
const vehicleTypes = new Map<string, CatalogItem>();
export function cargoVehicle(code?: string | null) {
    if (!code) return false;
    const item = vehicleTypes.get(code);
    if (!item?.appliesTo) return legacyCargoVehicles.includes(code);
    return item.appliesTo.includes('CARGO') && !item.appliesTo.includes('PASSENGER');
}
export function useCatalog(kind: EditableCatalog, enabled = true, includeInactive = false) {
    return useQuery({
        queryKey: includeInactive ? ['catalog', kind, 'labels'] : ['catalog', kind],
        enabled,
        queryFn: async ({ signal }) => {
            const items = await request<CatalogItem[]>(
                `/api/catalog?kind=${kind}${includeInactive ? '&includeInactive=true' : ''}`,
                { signal },
            );
            const list = Array.isArray(items) ? items : [];
            if (kind === 'VEHICLE_TYPE') for (const item of list) vehicleTypes.set(item.code, item);
            return list;
        },
    });
}
export const catalogKey = (kind: EditableCatalog, code: string) => `${labelKeys[kind]}.${code}`;
export function useCatalogLabel(kind: EditableCatalog) {
    const { language, t } = useLanguage();
    const result = useCatalog(kind, true, true);
    return (code: string) => {
        const item = result.data?.find((value) => value.code === code);
        const key = catalogKey(kind, code);
        return item ? localName(item, language, key) : hasTranslation(key) ? t(key) : code;
    };
}
export function useCatalogOptions(kind: EditableCatalog, usage?: CatalogUsage, keep?: string) {
    const result = useCatalog(kind, true, true);
    const label = useCatalogLabel(kind);
    const items = (result.data ?? []).filter(
        (item) =>
            item.code === keep ||
            (item.active !== false && (!usage || !item.appliesTo || item.appliesTo.includes(usage))),
    );
    return {
        result,
        options: items.map((item) => ({ value: item.code, label: label(item.code) })),
    };
}
export function CatalogLabel({ kind, code }: { kind: EditableCatalog; code: string }) {
    return <>{useCatalogLabel(kind)(code)}</>;
}
export function CatalogSelect({
    kind,
    id,
    name,
    label,
    value,
    error,
    onChange,
}: {
    kind: EditableCatalog;
    id: string;
    name: string;
    label: string;
    value: string;
    error?: string;
    onChange: (code: string) => void;
}) {
    const { t, language } = useLanguage();
    const result = useCatalog(kind);
    const missing = !!value && !!result.data && !result.data.some((item) => item.code === value);
    return (
        <Field id={id} name={name} label={label} error={error || (missing ? 'catalog_inactive' : undefined)}>
            <select
                id={id}
                className="sg-select"
                value={value}
                required
                disabled={!result.data}
                aria-invalid={!!error || missing}
                onChange={(event) => onChange(event.target.value)}
            >
                <option value="">{t('common.choose')}</option>
                {missing && (
                    <option value={value} disabled>
                        {t('catalogs.chooseAgain')}
                    </option>
                )}
                {result.data?.map((item) => (
                    <option key={item.code} value={item.code}>
                        {localName(item, language, catalogKey(kind, item.code))}
                    </option>
                ))}
            </select>
            {result.isPending ? (
                <State />
            ) : result.isError ? (
                <State state="error" retry={() => void result.refetch()} />
            ) : !result.data.length ? (
                <p role="status" className="sg-hint">
                    {t('catalogs.noActive')}
                </p>
            ) : null}
        </Field>
    );
}
