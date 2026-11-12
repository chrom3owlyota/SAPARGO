import { useEffect, useId, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { FormError, Icon, State } from './ui';
import {
    checkPhotos,
    PhotoAddTile,
    PhotoErrors,
    PhotoTile,
    PHOTO_TYPES,
    type PhotoShape,
} from './PhotoPicker';

export type PhotoOwner =
    'PROFILE' | 'VEHICLE' | 'CARGO_REQUEST' | 'PARCEL_ORDER' | 'PARCEL_REQUEST' | 'COMPLAINT';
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
function ReplaceButton({ disabled, onFile }: { disabled: boolean; onFile: (file: File) => void }) {
    const id = useId();
    const { t } = useLanguage();
    return (
        <>
            <input
                id={id}
                type="file"
                className="sg-visually-hidden"
                accept={PHOTO_TYPES.join(',')}
                disabled={disabled}
                onChange={(event) => {
                    const file = event.target.files?.[0];
                    event.target.value = '';
                    if (file) onFile(file);
                }}
            />
            <label
                htmlFor={id}
                className={`photo-tile__action${disabled ? ' is-disabled' : ''}`}
                title={t('photos.replace')}
            >
                <Icon name="refresh" size={18} />
                <span className="sg-visually-hidden">{t('photos.replace')}</span>
            </label>
        </>
    );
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
    const hint = useId();
    const [busy, setBusy] = useState('');
    const [uploading, setUploading] = useState<{ file: File; url: string }[]>([]);
    const [problems, setProblems] = useState<string[]>([]);
    const [error, setError] = useState<unknown>();
    const [notice, setNotice] = useState('');
    const lock = useRef(false);
    const shape: PhotoShape = ownerType === 'PROFILE' ? 'round' : 'wide';
    const limit = ownerType === 'PROFILE' ? 1 : 6;
    useEffect(() => () => uploading.forEach((entry) => URL.revokeObjectURL(entry.url)), [uploading]);
    async function change(target: string, action: () => Promise<unknown>, done: string) {
        if (lock.current) return;
        lock.current = true;
        setBusy(target);
        setError(undefined);
        setNotice('');
        try {
            await action();
            await client.invalidateQueries({ queryKey: ['photos'] });
            setNotice(done);
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy('');
            setUploading([]);
        }
    }
    if (photos.isPending) return <State />;
    if (photos.isError) return <State state="error" retry={() => void photos.refetch()} />;
    if (!editable && !photos.data.length) return null;
    function add(files: File[]) {
        const result = checkPhotos(files, photos.data!.length, limit);
        setProblems(result.problems);
        if (!result.accepted.length) return;
        setUploading(result.accepted.map((file) => ({ file, url: URL.createObjectURL(file) })));
        void change('upload', () => uploadPhotos(ownerType, ownerId, result.accepted), 'photos.uploaded');
    }
    function replace(photo: Photo, file: File) {
        const result = checkPhotos([file], 0, 1);
        setProblems(result.problems);
        if (!result.accepted.length) return;
        const body = new FormData();
        body.append('file', file);
        void change(
            photo.id,
            () => request(`/api/photos/${photo.id}`, { method: 'PUT', body }),
            'photos.uploaded',
        );
    }
    const blocked = !!busy;
    const free = limit - photos.data.length - uploading.length;
    return (
        <section className="photos" aria-label={t('photos.title')} aria-busy={blocked}>
            <div className={`photo-grid photo-grid--${shape}`}>
                {photos.data.map((photo) => (
                    <PhotoTile
                        key={photo.id}
                        src={`${photo.url}?v=${photos.dataUpdatedAt}`}
                        alt={t('photos.image')}
                        shape={shape}
                        href={photo.url}
                        busy={busy === photo.id}
                    >
                        {editable && (
                            <>
                                <ReplaceButton disabled={blocked} onFile={(file) => replace(photo, file)} />
                                <button
                                    type="button"
                                    className="photo-tile__action"
                                    disabled={blocked}
                                    aria-label={t('photos.delete')}
                                    title={t('photos.delete')}
                                    onClick={() =>
                                        void change(
                                            photo.id,
                                            () => request(`/api/photos/${photo.id}`, { method: 'DELETE' }),
                                            'photos.deleted',
                                        )
                                    }
                                >
                                    <Icon name="close" size={18} />
                                </button>
                            </>
                        )}
                    </PhotoTile>
                ))}
                {uploading.map((entry) => (
                    <PhotoTile key={entry.url} src={entry.url} alt={entry.file.name} shape={shape} busy />
                ))}
                {editable && free > 0 && (
                    <PhotoAddTile
                        shape={shape}
                        multiple={free > 1}
                        disabled={blocked}
                        label={t(shape === 'round' ? 'photos.addAvatar' : 'photos.add')}
                        describedBy={hint}
                        onFiles={add}
                    />
                )}
            </div>
            {editable && (
                <p className="account-form__help" id={hint}>
                    {limit === 1 ? t('photos.hintOne') : t('future.photos.hint', { count: limit })}
                </p>
            )}
            <PhotoErrors problems={problems} limit={limit} />
            <FormError error={error} />
            {notice && (
                <p className="photo-notice" role="status">
                    {t(notice)}
                </p>
            )}
        </section>
    );
}