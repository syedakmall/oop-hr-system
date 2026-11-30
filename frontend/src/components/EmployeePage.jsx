import { ErrorState, Loading, useApi } from './ui';
import '../styles/employee-portal.css';

export default function EmployeePage({ title, load, children }) {
  const { data, loading, error, reload } = useApi(load, []);
  return (
    <div className="page employee-page">
      <div className="employee-location"><span>Employee portal</span><span aria-hidden="true">/</span>{title}</div>
      {error ? <ErrorState error={error} onRetry={reload} /> : loading ? <Loading label={`Loading ${title}`} /> : children(data)}
    </div>
  );
}
