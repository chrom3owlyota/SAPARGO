import { Link, useSearchParams } from 'react-router';
import { useLanguage } from '../i18n';
import { ComplaintList } from '../complaints/ComplaintList';
import { ComplaintForm } from '../complaints/ComplaintForm';
import { BackLink } from '../components/Back';
import { SectionTitle } from '../components/SectionTitle';
import { withSectionReturn } from '../navigation/sectionReturn';

export default function ComplaintsPage() {
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const create = params.has('new');
    return (
        <div className="sg-page">
            <section className="sg-container account-section sg-form">
                {create ? (
                    <h1>{t('complaints.new')}</h1>
                ) : (
                    <SectionTitle fallback="/profile.html">{t('complaints.mine')}</SectionTitle>
                )}
                {create ? (
                    <>
                        <BackLink to={withSectionReturn('/complaints.html', params)} />
                        <ComplaintForm />
                    </>
                ) : (
                    <>
                        {!params.has('id') && (
                            <Link
                                className="sg-btn sg-btn--outline"
                                to={withSectionReturn('/complaints.html?new=1', params)}
                            >
                                {t('complaints.new')}
                            </Link>
                        )}
                        <ComplaintList />
                    </>
                )}
            </section>
        </div>
    );
}
