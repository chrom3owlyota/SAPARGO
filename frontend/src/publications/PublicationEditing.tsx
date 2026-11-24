import { Link } from 'react-router';
import { useLanguage } from '../i18n';
import type { PublicationType } from '../types';

export type EditingState = 'editable' | 'locked' | 'closed';

export function PublicationEditing({
    type,
    id,
    state,
    lockedText = 'details.edit.locked',
}: {
    type: PublicationType;
    id: string;
    state: EditingState;
    lockedText?: string;
}) {
    const { t } = useLanguage();
    if (state === 'locked')
        return (
            <p className="sg-hint" role="note">
                {t(lockedText)}
            </p>
        );
    const editable = state === 'editable';
    return (
        <>
            <Link
                className="sg-btn sg-btn--outline"
                to={`/create.html?type=${type}&${editable ? 'edit' : 'repeat'}=${encodeURIComponent(id)}`}
            >
                {t(editable ? 'details.edit.edit' : 'details.edit.repeat')}
            </Link>
            {!editable && <p className="sg-hint">{t('details.edit.repeatHint')}</p>}
        </>
    );
}
