import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Mail, ArrowLeft, KeyRound, Lock, Loader2 } from 'lucide-react';
import { Button } from '../components/ui/Button';
import { api } from '../lib/api';
import { toast } from 'react-hot-toast';

export const ForgotPasswordPage = () => {
  const navigate = useNavigate();
  const [step, setStep] = useState<'request' | 'reset'>('request');
  const [email, setEmail] = useState('');
  const [token, setToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [info, setInfo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleRequestReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await api.auth.forgotPassword(email);
      setInfo(res.message);
      if (res.devResetToken) {
        setToken(res.devResetToken);
        toast.success('Reset token generated (development mode)');
      } else {
        toast.success('If an account exists, check the inbox for reset instructions');
      }
      setStep('reset');
    } catch (err: any) {
      setError(err.message || 'Failed to initiate password reset');
    } finally {
      setLoading(false);
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await api.auth.resetPassword(token, newPassword);
      toast.success(res.message);
      navigate('/auth/login');
    } catch (err: any) {
      setError(err.message || 'Failed to reset password');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-8">
      <div className="space-y-2">
        <h2 className="text-3xl font-bold font-headline tracking-tight text-on-surface">Reset Password</h2>
        <p className="text-outline">
          {step === 'request'
            ? "Enter your email and we'll send reset instructions if email delivery is configured."
            : 'Enter your reset token and choose a new password.'}
        </p>
      </div>

      {info && (
        <div className="p-4 bg-primary/10 text-primary rounded-xl text-sm font-medium">
          {info}
        </div>
      )}

      {error && (
        <div className="p-4 bg-error-container text-on-error-container rounded-xl text-sm font-medium">
          {error}
        </div>
      )}

      {step === 'request' ? (
        <form onSubmit={handleRequestReset} className="space-y-6">
          <div className="space-y-1">
            <label className="text-xs font-bold text-outline uppercase tracking-widest">Email Address</label>
            <div className="relative">
              <Mail className="absolute left-4 top-1/2 -translate-y-1/2 text-outline" size={18} />
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="name@company.com"
                className="w-full bg-surface-container-low border-none rounded-xl py-3 pl-12 pr-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none"
              />
            </div>
          </div>

          <Button type="submit" variant="gradient" className="w-full py-4 text-lg" disabled={loading}>
            {loading ? <Loader2 className="animate-spin" size={20} /> : 'Send Reset Instructions'}
          </Button>
        </form>
      ) : (
        <form onSubmit={handleResetPassword} className="space-y-6">
          <div className="space-y-4">
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">Reset Token</label>
              <div className="relative">
                <KeyRound className="absolute left-4 top-1/2 -translate-y-1/2 text-outline" size={18} />
                <input
                  type="text"
                  required
                  value={token}
                  onChange={(e) => setToken(e.target.value)}
                  placeholder="Paste reset token"
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 pl-12 pr-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none"
                />
              </div>
            </div>
            <div className="space-y-1">
              <label className="text-xs font-bold text-outline uppercase tracking-widest">New Password</label>
              <div className="relative">
                <Lock className="absolute left-4 top-1/2 -translate-y-1/2 text-outline" size={18} />
                <input
                  type="password"
                  required
                  minLength={6}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full bg-surface-container-low border-none rounded-xl py-3 pl-12 pr-4 focus:ring-2 focus:ring-primary/20 focus:bg-surface-container-lowest transition-all text-sm outline-none"
                />
              </div>
            </div>
          </div>

          <Button type="submit" variant="gradient" className="w-full py-4 text-lg" disabled={loading}>
            {loading ? <Loader2 className="animate-spin" size={20} /> : 'Update Password'}
          </Button>
        </form>
      )}

      <p className="text-center text-sm text-outline">
        <Link to="/auth/login" className="text-primary font-bold hover:underline flex items-center justify-center gap-2">
          <ArrowLeft size={16} />
          Back to login
        </Link>
      </p>
    </div>
  );
};
