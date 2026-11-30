import { useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Plus, Search, Users } from 'lucide-react';
import { api } from '../api';
import { DeptLabel, EmptyState, ErrorState, Loading, ScorePill, StatusTag, TypeTag, Who, useApi } from '../components/ui';
import { DEPARTMENTS, TYPES, formatRM, rowLink } from '../utils';
import EmployeeForm from './EmployeeForm';

const DEFAULT_FILTERS = { q: '', department: '', type: '', grade: '', status: 'active' };

export default function Employees() {
  const navigate = useNavigate();
  const { data, loading, error, reload } = useApi(() => Promise.all([api.employeeDirectory(), api.salaryRanges()]), []);
  const [showForm, setShowForm] = useState(false);

  // filters live in the URL
  const [params, setParams] = useSearchParams();
  const filters = Object.fromEntries(Object.keys(DEFAULT_FILTERS).map((k) => [k, params.get(k) ?? DEFAULT_FILTERS[k]]));
  const set = (key) => (e) => {
    const next = new URLSearchParams(params);
    const value = e.target.value;
    if (value === DEFAULT_FILTERS[key]) next.delete(key); else next.set(key, value);
    setParams(next, { replace: true });
  };

  const [directory, salaryRanges] = data || [];
  const employees = directory?.employees;

  const filtered = useMemo(() => {
    const s = filters.q.trim().toLowerCase();
    return (employees ?? []).filter((e) =>
      (!s || e.name.toLowerCase().includes(s) || e.id.toLowerCase().includes(s) || e.position.toLowerCase().includes(s)) &&
      (!filters.department || e.department === filters.department) &&
      (!filters.type || e.type === filters.type) &&
      (!filters.grade || e.grade === Number(filters.grade)) &&
      (filters.status === 'all' || (filters.status === 'active') === e.active),
    );
  }, [employees, filters.q, filters.department, filters.type, filters.grade, filters.status]);

  const filtering = params.toString() !== '';

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h1>Employees</h1>
          <p>{directory?.active ?? '-'} active of {directory?.total ?? '-'} total</p>
        </div>
        <button type="button" className="btn btn--primary" onClick={() => setShowForm(true)} disabled={!data}>
          <Plus size={16} aria-hidden="true" /> Add employee
        </button>
      </header>

      <div className="filters" role="search">
        <div className="with-icon filters-search">
          <Search size={16} aria-hidden="true" />
          <input className="input" name="q" type="search" aria-label="Search employees"
            placeholder="Search name, ID or position" value={filters.q} onChange={set('q')} />
        </div>
        <select className="select" name="department" aria-label="Department" value={filters.department} onChange={set('department')}>
          <option value="">All departments</option>
          {DEPARTMENTS.map((d) => <option key={d}>{d}</option>)}
        </select>
        <select className="select" name="type" aria-label="Employment type" value={filters.type} onChange={set('type')}>
          <option value="">All types</option>
          {TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
        </select>
        <select className="select" name="grade" aria-label="Grade" value={filters.grade} onChange={set('grade')}>
          <option value="">All grades</option>
          {[1, 2, 3, 4, 5].map((g) => <option key={g} value={g}>G{g}</option>)}
        </select>
        <select className="select" name="status" aria-label="Status" value={filters.status} onChange={set('status')}>
          <option value="active">Active</option>
          <option value="inactive">Inactive</option>
          <option value="all">All</option>
        </select>
      </div>

      {loading && !data ? <Loading rows={8} label="Loading employees" /> : error ? <ErrorState error={error} onRetry={reload} /> :
        filtered.length === 0 ? (
          <EmptyState icon={Users} title="No employees match"
            message="Try another search, or clear the filters."
            action={filtering && (
              <button type="button" className="btn btn--sm" onClick={() => setParams({}, { replace: true })}>Clear filters</button>
            )} />
        ) : (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Department</th>
                  <th>Position</th>
                  <th>Type</th>
                  <th>Grade</th>
                  <th className="num">Monthly pay</th>
                  <th className="num">Latest score</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((e) => (
                  <tr key={e.id} {...rowLink(navigate, `/employees/${e.id}`)}>
                    <td>
                      <Who name={e.name} meta={[<span key="id" className="mono">{e.id}</span>, e.email]} />
                    </td>
                    <td><DeptLabel department={e.department} /></td>
                    <td>{e.position}</td>
                    <td><TypeTag employee={e} /></td>
                    <td><span className="mono">{e.gradeCode}</span></td>
                    <td className="num">{formatRM(e.monthlyPay)}</td>
                    <td className="num"><ScorePill score={e.latestScore} meets={e.latestMeetsTarget} /></td>
                    <td><StatusTag active={e.active} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

      {showForm && (
        <EmployeeForm
          salaryRanges={salaryRanges}
          onClose={() => setShowForm(false)}
          onSaved={(saved) => {
            setShowForm(false);
            navigate(`/employees/${saved.id}`);
          }}
        />
      )}
    </div>
  );
}
