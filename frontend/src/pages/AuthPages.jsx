import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await login(email, password);
      navigate('/tasks');
    } catch (err) {
      setError(err.message || 'Login failed');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-container">
      <div className="card">
        <h1 style={{ marginTop: 0, fontSize: '1.45rem' }}>Stacklab Project Hub</h1>
        <p className="page-subtitle" style={{ marginBottom: '1.1rem' }}>
          Sign in with your account credentials.
        </p>

        {error && <div className="alert alert-error">{error}</div>}

        <form onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="login-email">Email</label>
            <input
              id="login-email"
              type="email"
              required
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="you@company.com"
            />
          </div>
          <div className="field">
            <label htmlFor="login-password">Password</label>
            <input
              id="login-password"
              type="password"
              required
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Enter password"
            />
          </div>
          <button type="submit" className="btn btn-primary" style={{ width: '100%' }} disabled={submitting}>
            {submitting ? 'Signing in...' : 'Sign In'}
          </button>
        </form>

        <div style={{ marginTop: '1rem', fontSize: '0.9rem', display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.5rem' }}>
          <span>
            New employee? <Link to="/register">Register account</Link>
          </span>
          <a href="/swagger-ui.html" target="_blank" rel="noreferrer">
            Swagger API Docs
          </a>
        </div>
      </div>
    </div>
  );
}

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setFieldErrors(null);
    setSubmitting(true);
    try {
      await register(fullName, email, password);
      navigate('/tasks');
    } catch (err) {
      setError(err.message || 'Registration failed');
      setFieldErrors(err.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-container">
      <div className="card">
        <h1 style={{ marginTop: 0, fontSize: '1.45rem' }}>Register Employee Account</h1>
        <p className="page-subtitle" style={{ marginBottom: '1.1rem' }}>
          Public self-registration always assigns the <strong>EMPLOYEE</strong> role.
        </p>

        {error && (
          <div className="alert alert-error">
            <div>{error}</div>
            {fieldErrors && (
              <ul style={{ margin: '0.35rem 0 0 1.1rem', padding: 0 }}>
                {Object.entries(fieldErrors).map(([k, v]) => (
                  <li key={k}>{k}: {v}</li>
                ))}
              </ul>
            )}
          </div>
        )}

        <form onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="reg-name">Full Name</label>
            <input
              id="reg-name"
              type="text"
              required
              minLength={2}
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Anil Kumar"
            />
          </div>
          <div className="field">
            <label htmlFor="reg-email">Work Email</label>
            <input
              id="reg-email"
              type="email"
              required
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="employee@company.com"
            />
          </div>
          <div className="field">
            <label htmlFor="reg-password">Password (8–72 characters)</label>
            <input
              id="reg-password"
              type="password"
              required
              minLength={8}
              maxLength={72}
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Minimum 8 characters"
            />
          </div>
          <button type="submit" className="btn btn-primary" style={{ width: '100%' }} disabled={submitting}>
            {submitting ? 'Creating account...' : 'Create Employee Account'}
          </button>
        </form>

        <div style={{ marginTop: '1rem', fontSize: '0.9rem', display: 'flex', justifyContent: 'space-between' }}>
          <span>
            Already registered? <Link to="/login">Sign in</Link>
          </span>
          <a href="/swagger-ui.html" target="_blank" rel="noreferrer">
            Swagger API Docs
          </a>
        </div>
      </div>
    </div>
  );
}
