import { useId, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { FormError, Icon, State } from './ui';
import { PhotoPicker } from './PhotoPicker';

export type PhotoOwner = 'PROFILE' | 'VEHICLE' | 'CARGO_REQUEST' | 'PARCEL_ORDER' | 'PARCEL_REQUEST' | 'COMPLAINT';
export interface Photo {
    id: string;
    url: string;
    createdAt: string;
}
export function usePhotos(ownerType: PhotoOwner, ownerId?: string) {
    const { account } = useSession();
    return useQuery({
        queryKey: ['photos', account?.id, ownerType, ownerId],
        enabled: !!ownerId,
        queryFn: ({ signal }) => request<Photo[]>(query('/api/photos', { ownerType, ownerId }), { signal }),
    });
}
export async function uploadPhotos(ownerType: PhotoOwner, ownerId: string, files: File[]) {
    if (!files.length) return;
    const body = new FormData();
    files.forEach((file) => body.append('files', file));
    return request<Photo[]>(query('/api/photos', { ownerType, ownerId }), { method: 'POST', body });
}
export function PhotoPreview({ ownerType, ownerId }: { ownerType: PhotoOwner; ownerId?: string }) {
    const photos = usePhotos(ownerType, ownerId);
    const { t } = useLanguage();
    const photo = photos.data?.[0];
    return photo ? (
        <img
            className="publication-photo"
            src={`${photo.url}?v=${photos.dataUpdatedAt}`}
            alt={t('photos.image')}
            loading="lazy"
        />
    ) : null;
}
export function Photos({
    ownerType,
    ownerId,
    editable = false,
}: {
    ownerType: PhotoOwner;
    ownerId: string;
    editable?: boolean;
}) {
    const photos = usePhotos(ownerType, ownerId);
    const client = useQueryClient();
    const { t } = useLanguage();
    const id = useId();
    const [files, setFiles] = useState<File[]>([]);
    const [generation, setGeneration] = useState(0);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    async function change(action: () => Promise<unknown>) {
        if (lock.current) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            await action();
            setFiles([]);
            setGeneration((value) => value + 1);
            await client.invalidateQueries({ queryKey: ['photos'] });
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    if (photos.isPending) return <State />;
    if (photos.isError) return <State state="error" retry={() => void photos.refetch()} />;
    const limit = ownerType === 'PROFILE' ? 1 : 6;
    return (
        <section className="photos" aria-label={t('photos.title')}>
            <div className="photo-picker__list">
                {photos.data.map((photo) => (
                    <figure className="photo-picker__item" key={photo.id}>
                        <a href={photo.url} target="_blank" rel="noreferrer">
                            <img
                                className="photo-picker__image"
                                src={`${photo.url}?v=${photos.dataUpdatedAt}`}
                                alt={t('photos.image')}
                                loading="lazy"
                            />
                        </a>
                        {editable && (
                            <div className="photo-controls">
                                <label className="sg-inline-action" htmlFor={`${id}-${photo.id}`}>
                                    {t('photos.replace')}
                                </label>
                                <input
                                    id={`${id}-${photo.id}`}
                                    type="file"
                                    accept="image/jpeg,image/png,image/webp"
                                    disabled={busy}
                                    className="photo-picker__input"
                                    onChange={(event) => {
                                        const file = event.target.files?.[0];
                                        event.target.value = '';
                                        if (!file) return;
                                        const body = new FormData();
                                        body.append('file', file);
                                        void change(() =>
                                            request(`/api/photos/${photo.id}`, { method: 'PUT', body }),
                                        );
                                    }}
                                />
                                <button
                                    type="button"
                                    className="sg-icon-btn"
                                    disabled={busy}
                                    aria-label={t('photos.delete')}
                                    onClick={() =>
                                        void change(() =>
                                            request(`/api/photos/${photo.id}`, { method: 'DELETE' }),
                                        )
                                    }
                                >
                                    <Icon name="close" size={18} />
                                </button>
                            </div>
                        )}
                    </figure>
                ))}
            </div>
            {editable && photos.data.length < limit && (
                <>
                    <PhotoPicker
                        key={generation}
                        limit={limit - photos.data.length}
                        onChange={setFiles}
                        disabled={busy}
                    />
                    {files.length > 0 && (
                        <button
                            type="button"
                            className="sg-btn sg-btn--outline"
                            disabled={busy}
                            onClick={() => void change(() => uploadPhotos(ownerType, ownerId, files))}
                        >
                            {t('photos.upload')}
                        </button>
                    )}
                </>
            )}
            <FormError error={error} />
        </section>
    );
}
