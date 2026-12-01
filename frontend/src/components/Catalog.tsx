import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { hasTranslation, localName, useLanguage } from '../i18n';
import { Field, State } from './ui';

export type EditableCatalog = 'ANIMAL_TYPE' | 'PARCEL_CATEGORY';
interface Item {
    code: string;
    nameRu: string;
    nameKy: string;
}
export function useCatalog(kind: EditableCatalog, enabled = true, includeInactive = false) {
    return useQuery({
        queryKey: includeInactive ? ['catalog', kind, 'labels'] : ['catalog', kind],
        enabled,
        queryFn: ({ signal }) =>
            request<Item[]>(`/api/catalog?kind=${kind}${includeInactive ? '&includeInactive=true' : ''}`, {
                signal,
            }),
    });
}
export const catalogKey = (kind: EditableCatalog, code: string) =>
    `${kind === 'ANIMAL_TYPE' ? 'animalType' : 'parcelCategory'}.${code}`;
export function useCatalogLabel(kind: EditableCatalog) {
    const { language, t } = useLanguage();
    const result = useCatalog(kind, true, true);
    return (code: string) => {
        const item = result.data?.find((value) => value.code === code);
        const key = catalogKey(kind, code);
        return item ? localName(item, language, key) : hasTranslation(key) ? t(key) : code;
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
