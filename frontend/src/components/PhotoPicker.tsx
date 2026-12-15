import { useEffect, useId, useRef, useState, type DragEvent, type ReactNode } from 'react';
import { useLanguage } from '../i18n';
import { FieldFeedback, Icon } from './ui';

export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const PHOTO_MAX_BYTES = 5 * 1024 * 1024;
export type PhotoShape = 'wide' | 'round';
const photoProblemCodes = ['typeError', 'sizeError', 'countError'];

export function checkPhotos(selected: File[], taken: number, limit: number, known: File[] = []) {
    const accepted: File[] = [];
    const problems = new Set<string>();
    for (const file of selected) {
        if (!PHOTO_TYPES.includes(file.type)) {
            problems.add('typeError');
            continue;
        }
        if (!file.size || file.size > PHOTO_MAX_BYTES) {
            problems.add('sizeError');
            continue;
        }
        if (
            [...known, ...accepted].some(
                (entry) =>
                    entry.name === file.name &&
                    entry.size === file.size &&
                    entry.lastModified === file.lastModified,
            )
        )
            continue;
        if (taken + accepted.length >= limit) {
            problems.add('countError');
            continue;
        }
        accepted.push(file);
    }
    return { accepted, problems: [...problems] };
}

export function PhotoErrors({ problems, limit, id }: { problems: string[]; limit: number; id?: string }) {
    const { t } = useLanguage();
    if (!problems.length) return null;
    return (
        <p role="alert" className="photo-picker__error" id={id}>
            {problems.map((problem) => t(`future.photos.${problem}`, { count: limit })).join(' ')}
        </p>
    );
}

export function PhotoAddTile({
    shape,
    multiple,
    disabled,
    label,
    describedBy,
    onFiles,
}: {
    shape: PhotoShape;
    multiple: boolean;
    disabled?: boolean;
    label: string;
    describedBy?: string;
    onFiles: (files: File[]) => void;
}) {
    const id = useId();
    const { t } = useLanguage();
    const [over, setOver] = useState(false);
    function drop(event: DragEvent) {
        event.preventDefault();
        setOver(false);
        if (!disabled) onFiles([...event.dataTransfer.files]);
    }
    return (
        <div
            className={`photo-tile photo-tile--add photo-tile--${shape}${over ? ' is-over' : ''}${disabled ? ' is-disabled' : ''}`}
            onDragOver={(event) => {
                event.preventDefault();
                if (!disabled) setOver(true);
            }}
            onDragLeave={() => setOver(false)}
            onDrop={drop}
        >
            <input
                className="sg-visually-hidden photo-tile__input"
                id={id}
                type="file"
                accept={PHOTO_TYPES.join(',')}
                multiple={multiple}
                disabled={disabled}
                aria-describedby={describedBy}
                onChange={(event) => {
                    const files = [...(event.target.files || [])];
                    event.target.value = '';
                    if (files.length) onFiles(files);
                }}
            />
            <label className="photo-tile__add" htmlFor={id}>
                <Icon name="plus" size={26} />
                <span>{label}</span>
                {shape === 'wide' && <small>{t('photos.drop')}</small>}
            </label>
        </div>
    );
}

export function PhotoTile({
    src,
    alt,
    shape,
    busy,
    href,
    children,
}: {
    src: string;
    alt: string;
    shape: PhotoShape;
    busy?: boolean;
    href?: string;
    children?: ReactNode;
}) {
    const { t } = useLanguage();
    const image = <img className="photo-tile__image" src={src} alt={alt} loading="lazy" />;
    return (
        <figure className={`photo-tile photo-tile--${shape}${busy ? ' is-busy' : ''}`}>
            {href ? (
                <a href={href} target="_blank" rel="noreferrer">
                    {image}
                </a>
            ) : (
                image
            )}
            {busy && (
                <span className="photo-tile__busy" role="status">
                    <span className="sg-spinner" aria-hidden="true" />
                    <span className="sg-visually-hidden">{t('photos.uploading')}</span>
                </span>
            )}
            {children && <div className="photo-tile__actions">{children}</div>}
        </figure>
    );
}

export function PhotoReplaceButton({
    disabled,
    onFile,
}: {
    disabled: boolean;
    onFile: (file: File) => void;
}) {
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
export function PhotoPicker({
    limit = 6,
    initial = [],
    onChange,
    disabled = false,
    shape = 'wide',
}: {
    limit?: number;
    initial?: File[];
    onChange?: (files: File[]) => void;
    disabled?: boolean;
    shape?: PhotoShape;
}) {
    const id = useId();
    const { t } = useLanguage();
    const urls = useRef(new Set<string>());
    const [files, setFiles] = useState<{ file: File; url: string }[]>(() =>
        initial.slice(0, limit).map((file) => {
            const url = URL.createObjectURL(file);
            urls.current.add(url);
            return { file, url };
        }),
    );
    const [problems, setProblems] = useState<string[]>([]);
    const hint = t('future.photos.hint', { count: limit });
    const allProblems = photoProblemCodes
        .map((code) => t(`future.photos.${code}`, { count: limit }))
        .join(' ');
    useEffect(
        () => () => {
            for (const url of urls.current) URL.revokeObjectURL(url);
            urls.current.clear();
        },
        [],
    );
    function add(selected: File[]) {
        if (disabled) return;
        const result = checkPhotos(
            selected,
            files.length,
            limit,
            files.map((entry) => entry.file),
        );
        const next = [
            ...files,
            ...result.accepted.map((file) => {
                const url = URL.createObjectURL(file);
                urls.current.add(url);
                return { file, url };
            }),
        ];
        setFiles(next);
        setProblems(result.problems);
        onChange?.(next.map((entry) => entry.file));
    }
    function replace(entry: { file: File; url: string }, selected: File) {
        if (disabled) return;
        const result = checkPhotos([selected], 0, 1);
        setProblems(result.problems);
        const file = result.accepted[0];
        if (!file) return;
        const url = URL.createObjectURL(file);
        urls.current.add(url);
        const next = files.map((value) => (value === entry ? { file, url } : value));
        URL.revokeObjectURL(entry.url);
        urls.current.delete(entry.url);
        setFiles(next);
        onChange?.(next.map((value) => value.file));
    }
    function remove(entry: { file: File; url: string }) {
        URL.revokeObjectURL(entry.url);
        urls.current.delete(entry.url);
        const next = files.filter((value) => value !== entry);
        setFiles(next);
        setProblems([]);
        onChange?.(next.map((value) => value.file));
    }
    return (
        <div className="photo-picker">
            <p className="sg-label">{t('future.photos.label')}</p>
            <div className={`photo-grid photo-grid--${shape}`}>
                {files.map((entry) => (
                    <PhotoTile key={entry.url} src={entry.url} alt={entry.file.name} shape={shape}>
                        <PhotoReplaceButton disabled={disabled} onFile={(file) => replace(entry, file)} />
                        <button
                            type="button"
                            disabled={disabled}
                            className="photo-tile__action"
                            aria-label={t('future.photos.remove', { name: entry.file.name })}
                            onClick={() => remove(entry)}
                        >
                            <Icon name="close" size={18} />
                        </button>
                    </PhotoTile>
                ))}
                {files.length < limit && (
                    <PhotoAddTile
                        shape={shape}
                        multiple={limit - files.length > 1}
                        disabled={disabled}
                        label={t('photos.add')}
                        describedBy={`${id}-hint`}
                        onFiles={add}
                    />
                )}
            </div>
            <FieldFeedback messages={[hint, allProblems]}>
                {problems.length ? (
                    <PhotoErrors
                        problems={photoProblemCodes.filter((code) => problems.includes(code))}
                        limit={limit}
                        id={`${id}-hint`}
                    />
                ) : (
                    <p className="account-form__help" id={`${id}-hint`}>
                        {hint}
                    </p>
                )}
            </FieldFeedback>
        </div>
    );
}
