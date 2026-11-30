import { useState } from 'react';
import { Loader2 } from 'lucide-react';
import { api } from '../api';
import { Modal } from '../components/ui';
import SalaryInput from '../components/SalaryInput';
import { useToast } from '../components/Toast';
import { DEPARTMENTS, TYPES, formatRM } from '../utils';

const EXTRA_FIELD = {
  FULL_TIME: { label: 'Monthly allowance (RM)', type: 'number', placeholder: 'e.g. 300' },
  CONTRACT: { label: 'Contract end date', type: 'date', placeholder: '' },
  INTERN: { label: 'University', type: 'text', placeholder: 'e.g. Universiti Malaya' },
};

function extraValue(emp) {
  if (!emp) return '';
  if (emp.type === 'FULL_TIME') return String(emp.allowance ?? '');
  if (emp.type === 'CONTRACT') return emp.contractEndDate || '';
  return emp.university || '';
}

// Add / edit employee. When editing, ID, type, grade and join date are locked.
export default function EmployeeForm({ employee, salaryRanges, onClose, onSaved }) {
  const toast = useToast();
  const editing = Boolean(employee);
  const [saving, setSaving] = useState(false);
  const [form, setForm] = useState({
    id: employee?.id || '',
    type: employee?.type || 'FULL_TIME',
    name: employee?.name || '',
    email: employee?.email || '',
    department: employee?.department || 'Engineering',
    position: employee?.position || '',
    grade: employee?.grade || 1,
    salary: employee?.salary ?? '',
    joinDate: employee?.joinDate || new Date().toISOString().slice(0, 10),
    extra: extraValue(employee),
  });

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));
  const isIntern = form.type === 'INTERN';
  const { grades, minStipend, maxStipend } = salaryRanges;
  const band = grades.find((g) => g.level === Number(form.grade));

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    try {
      const saved = editing
        ? await api.updateEmployee(employee.id, {
            name: form.name, email: form.email, department: form.department,
            position: form.position, salary: form.salary, extra: form.extra,
          })
        : await api.createEmployee({ ...form, grade: isIntern ? 1 : Number(form.grade) });
      toast.success(editing ? 'Employee updated' : 'Employee added', `${saved.name} (${saved.id})`);
      onSaved(saved);
    } catch (err) {
      toast.error(err); // e.g. DuplicateEmployeeIdException, InvalidInputException
    } finally {
      setSaving(false);
    }
  }

  const extra = EXTRA_FIELD[form.type];

  return (
    <Modal
      title={editing ? `Edit ${employee.name}` : 'Add employee'}
      onClose={onClose}
      footer={
        <>
          <button className="btn btn--quiet" type="button" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn btn--primary" form="employee-form" disabled={saving}>
            {saving && <Loader2 size={15} className="spin" aria-hidden="true" />} {editing ? 'Save changes' : 'Add employee'}
          </button>
        </>
      }
    >
      <form id="employee-form" onSubmit={submit} className="form-grid">
        <div className="field full">
          <span className="field-label" id="f-type">Employment type</span>
          <div className="keys" role="group" aria-labelledby="f-type">
            {TYPES.map((t) => (
              <button key={t.value} type="button" disabled={editing}
                aria-pressed={form.type === t.value}
                onClick={() => setForm((f) => ({ ...f, type: t.value, extra: '' }))}>
                {t.label}
              </button>
            ))}
          </div>
        </div>

        <div className="field">
          <label htmlFor="f-id">Employee ID</label>
          <input id="f-id" name="id" className="input" value={form.id} onChange={set('id')} disabled={editing}
            placeholder="Leave blank to auto-assign" />
          {!editing && <span className="hint">Format E001. Must be unique.</span>}
        </div>
        <div className="field">
          <label htmlFor="f-name">Full name</label>
          <input id="f-name" name="name" className="input" value={form.name} onChange={set('name')} required />
        </div>

        <div className="field">
          <label htmlFor="f-email">Email</label>
          <input id="f-email" name="email" type="email" className="input" value={form.email} onChange={set('email')} required />
        </div>
        <div className="field">
          <label htmlFor="f-dept">Department</label>
          <select id="f-dept" name="department" className="select" value={form.department} onChange={set('department')}>
            {DEPARTMENTS.map((d) => <option key={d}>{d}</option>)}
          </select>
        </div>

        <div className="field">
          <label htmlFor="f-pos">Position</label>
          <input id="f-pos" name="position" className="input" value={form.position} onChange={set('position')} required />
        </div>
        <div className="field">
          <label htmlFor="f-grade">Grade</label>
          <select id="f-grade" name="grade" className="select" value={isIntern ? 1 : form.grade} onChange={set('grade')}
            disabled={editing || isIntern}>
            {grades.map((g) => <option key={g.level} value={g.level}>{g.code}, {g.title}</option>)}
          </select>
          {editing && <span className="hint">Grade changes only through the Promotion Centre.</span>}
          {isIntern && !editing && <span className="hint">Interns start at G1.</span>}
        </div>

        <div className="field">
          <label htmlFor="f-salary">{isIntern ? 'Monthly stipend (RM)' : form.type === 'CONTRACT' ? 'Monthly rate (RM)' : 'Base salary (RM)'}</label>
          <SalaryInput id="f-salary" name="salary" value={form.salary} aria-describedby="f-band"
            min={isIntern ? minStipend : band?.minSalary} max={isIntern ? maxStipend : band?.maxSalary}
            onChange={(salary) => setForm((f) => ({ ...f, salary }))} required />
          <span id="f-band" className="hint">
            {isIntern ? `Stipend range ${formatRM(minStipend)} to ${formatRM(maxStipend)}`
              : band ? `${band.code} band: ${formatRM(band.minSalary)} to ${formatRM(band.maxSalary)}` : ''}
          </span>
        </div>
        <div className="field">
          <label htmlFor="f-join">Join date</label>
          <input id="f-join" name="joinDate" type="date" className="input" value={form.joinDate} onChange={set('joinDate')}
            disabled={editing} required />
        </div>

        <div className="field full">
          <label htmlFor="f-extra">{extra.label}</label>
          <input id="f-extra" name="extra" type={extra.type} className="input" value={form.extra} onChange={set('extra')}
            placeholder={extra.placeholder} />
        </div>
      </form>
    </Modal>
  );
}
