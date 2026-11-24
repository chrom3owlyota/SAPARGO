import { Link, useSearchParams } from 'react-router';
import { useLanguage } from '../i18n';
import { ComplaintList } from '../complaints/ComplaintList';
import { ComplaintForm } from '../complaints/ComplaintForm';
import { BackLink } from '../components/Back';

export default function ComplaintsPage() {
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const create = params.has('new');
    return (
        <div className="sg-page">
            <section className="sg-container account-section sg-form">
                <h1>{t(create ? 'complaints.new' : 'complaints.mine')}</h1>
                {create ? (
                    <>
                        <BackLink to="/complaints.html" />
                        <ComplaintForm />
                    </>
                ) : (
                    <>
                        {!params.has('id') && (
                            <Link className="sg-btn sg-btn--outline" to="/complaints.html?new=1">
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
