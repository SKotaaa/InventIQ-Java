import React, { useEffect, useRef } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { useStore } from '../store/useStore';
import { toast } from 'react-hot-toast';
import { api } from '../lib/api';

export const OAuthCallbackPage = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { setAuth, refreshAllData } = useStore();
  const hasProcessedCallback = useRef(false);

  useEffect(() => {
    if (hasProcessedCallback.current) return;
    hasProcessedCallback.current = true;

    const fragmentParams = new URLSearchParams(window.location.hash.slice(1));
    const code = fragmentParams.get('code');
    const error = searchParams.get('error') || fragmentParams.get('error');
    window.history.replaceState(window.history.state, document.title, window.location.pathname);

    if (error || !code) {
      if (error === 'oauth_cancelled') {
        toast('Google Sign-In was cancelled.');
      } else if (error === 'oauth_account_conflict') {
        toast.error('An account already exists for this email. Sign in with email and password instead.');
      } else if (error === 'oauth_email_unverified') {
        toast.error('Google must verify your email address before you can sign in.');
      } else if (error === 'oauth_email_missing') {
        toast.error('Google did not provide an email address for this account.');
      } else {
        toast.error('Google Sign-In failed. Please try again.');
      }
      navigate('/auth/login', { replace: true });
      return;
    }

    api.auth.exchangeOAuthCode(code).then(async (auth) => {
      setAuth(auth.user, auth.token);
      try {
        await refreshAllData();
      } catch {
        toast.error('Signed in, but some dashboard data could not be loaded.');
      }
      navigate('/dashboard', { replace: true });
    }).catch(() => {
      toast.error('Google Sign-In failed. Please try again.');
      navigate('/auth/login', { replace: true });
    });
  }, [searchParams, navigate, setAuth, refreshAllData]);

  return (
    <div className="flex flex-col items-center justify-center py-12 gap-4">
      <Loader2 className="animate-spin text-primary" size={36} />
      <p className="text-sm text-outline font-medium">Completing sign-in...</p>
    </div>
  );
};
