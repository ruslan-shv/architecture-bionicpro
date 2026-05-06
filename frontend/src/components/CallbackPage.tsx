import React, { useEffect } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';

const CallbackPage: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  useEffect(() => {
    const code = searchParams.get('code');
    const state = searchParams.get('state');

    if (code && state) {
      fetch(
        `${process.env.REACT_APP_AUTH_URL}/auth/callback?code=${code}&state=${state}`,
        { credentials: 'include' }
      )
        .then((res) => {
          if (res.redirected) {
            navigate('/');
          } else if (res.ok) {
            navigate('/');
          }
        })
        .catch(() => {
          navigate('/');
        });
    } else {
      navigate('/');
    }
  }, [searchParams, navigate]);

  return (
    <div className="flex items-center justify-center min-h-screen bg-gray-100">
      <div className="text-lg text-gray-600">Completing authentication...</div>
    </div>
  );
};

export default CallbackPage;
