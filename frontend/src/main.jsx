import React, { useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './style.css';

function App() {
  const [session, setSession] = useState(null);
  const [organizations, setOrganizations] = useState([]);
  const [tenant, setTenant] = useState('');
  const [projects, setProjects] = useState([]);
  const [quota, setQuota] = useState(null);
  const [project, setProject] = useState('');
  const [tasks, setTasks] = useState([]);
  const [audit, setAudit] = useState([]);
  const [keys, setKeys] = useState([]);
  const [members, setMembers] = useState([]);
  const [secret, setSecret] = useState('');
  const [error, setError] = useState('');
  const [mode, setMode] = useState('login');
  const [page, setPage] = useState('projects');
  const activeOrg = organizations.find(item => item.organizationId === tenant);
  const canManage = ['OWNER', 'ADMIN'].includes(activeOrg?.role);

  async function request(path, options = {}, token = session?.accessToken, organizationId = tenant) {
    const headers = { ...options.headers };
    if (options.body) headers['Content-Type'] = 'application/json';
    if (token) headers.Authorization = `Bearer ${token}`;
    if (organizationId) headers['X-Organization-Id'] = organizationId;
    const response = await fetch(`/api/v1${path}`, { ...options, headers });
    if (!response.ok) {
      const body = await response.json().catch(() => ({}));
      throw new Error(body.message || body.detail || `Request failed (${response.status})`);
    }
    return response.status === 204 ? null : response.json();
  }

  async function run(action) {
    setError('');
    try { await action(); } catch (err) { setError(err.message); }
  }

  async function authenticate(event) {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.currentTarget));
    await run(async () => {
      const auth = await request(`/auth/${mode === 'login' ? 'login' : 'register'}`, { method: 'POST', body: JSON.stringify(data) }, null, null);
      const orgs = await request('/me/organizations', {}, auth.accessToken, null);
      setSession(auth); setOrganizations(orgs); setTenant(orgs[0]?.organizationId || '');
    });
  }

  useEffect(() => {
    if (!tenant || !session) return;
    let cancelled = false;
    setProjects([]); setQuota(null); setProject(''); setTasks([]); setAudit([]); setKeys([]); setMembers([]); setSecret('');
    request('/projects').then(data => { if (!cancelled) setProjects(data); }).catch(err => { if (!cancelled) setError(err.message); });
    request('/quotas/projects').then(data => { if (!cancelled) setQuota(data); }).catch(err => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [tenant, session]);

  useEffect(() => {
    if (!project || !tenant) { setTasks([]); return; }
    let cancelled = false;
    request(`/projects/${project}/tasks`).then(data => { if (!cancelled) setTasks(data); }).catch(err => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [project, tenant]);

  useEffect(() => {
    if (!tenant || !canManage) return;
    let cancelled = false;
    if (page === 'audit' || page === 'keys' || page === 'members') {
      request(page === 'audit' ? '/audit-events' : page === 'keys' ? '/api-keys' : '/members').then(data => {
        if (!cancelled) (page === 'audit' ? setAudit : page === 'keys' ? setKeys : setMembers)(data);
      }).catch(err => { if (!cancelled) setError(err.message); });
    }
    return () => { cancelled = true; };
  }, [page, tenant, canManage]);

  function signOut() { setSession(null); setOrganizations([]); setTenant(''); setSecret(''); setError(''); setPage('projects'); }

  if (!session) return <main className="auth-shell"><div className="auth-intro"><span className="brand">TENANTHUB <i> / </i> WORKSPACE</span><div><p className="eyebrow">THE SPACE BETWEEN IDEAS AND DONE</p><h1>Good work<br /><em>belongs together.</em></h1><p>One secure home for your team's projects, tasks, and operations.</p></div><small>BUILT FOR TEAMS THAT BUILD</small></div><section className="auth-panel"><div className="auth-box"><p className="eyebrow">YOUR WORKSPACE AWAITS</p><h2>{mode === 'login' ? 'Welcome back.' : 'Start something.'}</h2><p className="muted">{mode === 'login' ? 'Sign in to continue to TenantHub.' : 'Create your account and first organization.'}</p>{error && <p className="error" role="alert">{error}</p>}<form onSubmit={authenticate}>{mode === 'register' && <><label>YOUR NAME<input name="displayName" required maxLength="120" /></label><label>ORGANIZATION<input name="organizationName" required maxLength="120" /></label></>}<label>EMAIL ADDRESS<input name="email" type="email" required maxLength="320" /></label><label>PASSWORD<input name="password" type="password" required minLength="12" maxLength="72" /></label><button type="submit">{mode === 'login' ? 'Sign in' : 'Create workspace'} <span>↗</span></button></form><p className="switch">{mode === 'login' ? 'New around here?' : 'Already have an account?'} <button className="text-button" onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError(''); }}>{mode === 'login' ? 'Create a workspace' : 'Sign in'}</button></p></div></section></main>;

  return <div className="app"><aside className="sidebar"><div className="brand">TENANTHUB <i>/</i></div><p className="side-label">WORKSPACE</p><select aria-label="Organization" value={tenant} onChange={event => { setTenant(event.target.value); setPage('projects'); }}><option value="" disabled>Select organization</option>{organizations.map(org => <option key={org.organizationId} value={org.organizationId}>{org.organizationName}</option>)}</select><nav>{[['projects', 'Projects'], ...(canManage ? [['keys', 'API keys'], ['audit', 'Audit log'], ['members', 'Add member']] : [])].map(([id, label], index) => <button key={id} className={page === id ? 'active' : ''} onClick={() => { setPage(id); setSecret(''); setError(''); }}><span>0{index + 1}</span>{label}</button>)}</nav><div className="side-footer"><span className="avatar">{session.email.slice(0, 1).toUpperCase()}</span><div><strong>{session.email}</strong><small>{activeOrg?.role || 'No organization'}</small></div><button className="logout" onClick={signOut}>Sign out</button></div></aside><main className="content"><header><span>WORKSPACE / {page.toUpperCase()}</span><span className="status-dot">SECURE SESSION</span></header><div className="content-inner"><p className="eyebrow">{activeOrg?.organizationName || 'WORKSPACE'} / {activeOrg?.role}</p><div className="page-heading"><div><h1>{page === 'projects' ? 'The work, in motion.' : page === 'keys' ? 'Keys to the work.' : page === 'audit' ? 'The record.' : 'Grow your team.'}</h1><p className="muted">{page === 'projects' ? 'A clear view of what your team is building.' : page === 'keys' ? 'Manage credentials for this organization.' : page === 'audit' ? 'A trail of important workspace activity.' : 'Add an existing TenantHub user by their user ID.'}</p></div><span className="date">{new Intl.DateTimeFormat('en', { month: 'short', year: 'numeric' }).format(new Date()).toUpperCase()}</span></div>{error && <p className="error" role="alert">{error}</p>}
  {page === 'projects' && <div className="layout"><section className="panel"><div className="panel-title"><div><span className="index">01 / PROJECTS</span><h2>Your projects</h2>{quota && <p className="muted">{quota.used} of {quota.limit} projects used</p>}</div><span className="count">{String(projects.length).padStart(2, '0')}</span></div>{canManage && <form className="inline-form" onSubmit={event => { event.preventDefault(); const form = event.currentTarget; const name = new FormData(form).get('name'); run(async () => { await request('/projects', { method: 'POST', body: JSON.stringify({ name }) }); setProjects(await request('/projects')); setQuota(await request('/quotas/projects')); form.reset(); }); }}><input name="name" aria-label="Project name" placeholder="Name a new project" required maxLength="120" /><button>ADD +</button></form>}<div className="list">{projects.map((item, i) => <button key={item.id} className={`list-item ${project === item.id ? 'selected' : ''}`} onClick={() => setProject(item.id)}><span className="item-number">{String(i + 1).padStart(2, '0')}</span><strong>{item.name}</strong><span>↗</span></button>)}{!projects.length && <p className="empty">No projects yet. This is where the work begins.</p>}</div></section><section className="panel task-panel"><div className="panel-title"><div><span className="index">02 / TASKS</span><h2>{projects.find(item => item.id === project)?.name || 'Select a project'}</h2></div></div>{project ? <><form className="inline-form" onSubmit={event => { event.preventDefault(); const form = event.currentTarget; const title = new FormData(form).get('title'); run(async () => { await request(`/projects/${project}/tasks`, { method: 'POST', body: JSON.stringify({ title }) }); setTasks(await request(`/projects/${project}/tasks`)); form.reset(); }); }}><input name="title" aria-label="Task title" placeholder="Add a task" required maxLength="200" /><button>ADD +</button></form>{tasks.map(task => <div className="task" key={task.id}><span>{task.title}</span><select aria-label={`Status for ${task.title}`} value={task.status} onChange={event => run(async () => { await request(`/projects/${project}/tasks/${task.id}/status`, { method: 'PATCH', body: JSON.stringify({ status: event.target.value }) }); setTasks(await request(`/projects/${project}/tasks`)); })}><option>TODO</option><option>IN_PROGRESS</option><option>DONE</option></select></div>)}{!tasks.length && <p className="empty">Nothing on the list yet.</p>}</> : <p className="empty">Choose a project to see its tasks.</p>}</section></div>}
  {page === 'keys' && <section className="panel"><div className="panel-title"><div><span className="index">CREDENTIALS / MANAGE</span><h2>API keys</h2></div></div><p className="muted">Read-only project and task access. Send the key in X-API-Key and select its organization. Secrets are shown only once.</p><form className="inline-form" onSubmit={event => { event.preventDefault(); const form = event.currentTarget; const name = new FormData(form).get('name'); run(async () => { const result = await request('/api-keys', { method: 'POST', body: JSON.stringify({ name }) }); setSecret(result.secret); setKeys(await request('/api-keys')); form.reset(); }); }}><input name="name" aria-label="API key name" placeholder="Key name" required maxLength="120" /><button>CREATE +</button></form>{secret && <div className="secret" role="status"><strong>Copy this key now. It will not be shown again.</strong><code>{secret}</code><button onClick={() => setSecret('')}>Dismiss</button></div>}{keys.map(key => <div className="task" key={key.id}><span>{key.name} <small>{key.revokedAt ? 'REVOKED' : 'ACTIVE'}</small></span>{!key.revokedAt && <button className="text-button" onClick={() => run(async () => { await request(`/api-keys/${key.id}`, { method: 'DELETE' }); setKeys(await request('/api-keys')); })}>Revoke</button>}</div>)}</section>}
  {page === 'audit' && <section className="panel"><span className="index">ACTIVITY / LATEST 100</span><h2>Workspace activity</h2>{audit.map(event => <div className="task" key={event.id}><span>{event.action.replaceAll('_', ' ')} <small>{event.resourceId}</small></span><time>{new Date(event.createdAt).toLocaleString()}</time></div>)}{!audit.length && <p className="empty">No events to show.</p>}</section>}
  {page === 'members' && <section className="panel"><span className="index">PEOPLE / INVITE</span><h2>Add an existing user</h2><p className="muted">Only owners can add members. The user must already have an account.</p><form className="member-form" onSubmit={event => { event.preventDefault(); const form = event.currentTarget; const data = Object.fromEntries(new FormData(form)); run(async () => { await request('/members', { method: 'POST', body: JSON.stringify(data) }); setMembers(await request('/members')); form.reset(); }); }}><label>USER ID<input name="userId" required placeholder="User UUID" /></label><label>ROLE<select name="role"><option>MEMBER</option><option>ADMIN</option></select></label><button disabled={activeOrg?.role !== 'OWNER'}>Add member ↗</button></form><div className="list">{members.map(member => <div className="task" key={member.membershipId}><span>{member.userId}<small>{member.role} / {member.active ? 'ACTIVE' : 'INACTIVE'}</small></span>{activeOrg?.role === 'OWNER' && member.role !== 'OWNER' && <><select aria-label={`Role for ${member.userId}`} value={member.role} onChange={event => { const role = event.target.value; run(async () => { await request(`/members/${member.membershipId}`, { method: 'PATCH', body: JSON.stringify({ role, active: member.active }) }); setMembers(await request('/members')); }); }}><option>MEMBER</option><option>ADMIN</option></select><button className="text-button" onClick={() => run(async () => { await request(`/members/${member.membershipId}`, { method: 'PATCH', body: JSON.stringify({ role: member.role, active: !member.active }) }); setMembers(await request('/members')); })}>{member.active ? 'Deactivate' : 'Restore'}</button></>}</div>)}</div></section>}
  <footer>MADE FOR THE WORK THAT MATTERS <span>TENANTHUB / 01</span></footer></div></main></div>;
}

createRoot(document.getElementById('root')).render(<App />);
