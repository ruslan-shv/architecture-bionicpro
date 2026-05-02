import React, { useState, useEffect } from 'react';

const AUTH_URL = process.env.REACT_APP_AUTH_URL || 'http://localhost:8000';

interface ReportRow {
  reportDate: string;
  totalSteps: number;
  avgBatteryLevel: number;
  minBatteryLevel: number;
  avgSignalStrength: number;
  errorCount: number;
  totalWearHours: number;
  recordsCount: number;
  prosthesisModel: string;
}

interface ReportResponse {
  user: string;
  period: { from: string; to: string };
  last_etl_date: string;
  records?: number;
  data?: ReportRow[];
  message?: string;
  error?: string;
  cached?: boolean;
  cdn_url?: string;
}

const ReportPage: React.FC = () => {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [user, setUser] = useState<any>(null);
  const [checkingAuth, setCheckingAuth] = useState(true);
  const [report, setReport] = useState<ReportResponse | null>(null);

  useEffect(() => {
    fetch(`${AUTH_URL}/auth/me`, { credentials: 'include' })
      .then((res) => {
        if (res.ok) return res.json();
        throw new Error('Not authenticated');
      })
      .then((data) => {
        setUser(data);
        setCheckingAuth(false);
      })
      .catch(() => {
        setCheckingAuth(false);
      });
  }, []);

  const handleLogin = () => {
    window.location.href = `${AUTH_URL}/auth/login`;
  };

  const handleLogout = async () => {
    await fetch(`${AUTH_URL}/auth/logout`, {
      method: 'POST',
      credentials: 'include',
    });
    setUser(null);
    setReport(null);
  };

  const fetchReport = async () => {
    try {
      setLoading(true);
      setError(null);
      setReport(null);

      const response = await fetch(`${AUTH_URL}/api/reports`, {
        credentials: 'include',
      });

      if (response.status === 401) {
        setUser(null);
        setError('Session expired. Please login again.');
        return;
      }

      if (response.status === 403) {
        const body = await response.json();
        setError(body.error || 'Access denied');
        return;
      }

      if (!response.ok) {
        throw new Error(`Server error: ${response.status}`);
      }

      const data: ReportResponse = await response.json();
      setReport(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'An error occurred');
    } finally {
      setLoading(false);
    }
  };

  const downloadReport = () => {
    if (!report) return;
    const blob = new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `report_${report.period.from}_${report.period.to}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  if (checkingAuth) {
    return (
      <div className="flex items-center justify-center min-h-screen bg-gray-100">
        <div className="text-lg text-gray-600">Loading...</div>
      </div>
    );
  }

  if (!user) {
    return (
      <div className="flex flex-col items-center justify-center min-h-screen bg-gray-100">
        <div className="p-8 bg-white rounded-lg shadow-md text-center">
          <h1 className="text-2xl font-bold mb-6">BionicPRO Reports</h1>
          <p className="text-gray-600 mb-6">Please log in to access your reports</p>
          <button
            onClick={handleLogin}
            className="px-6 py-2 bg-blue-500 text-white rounded hover:bg-blue-600 transition-colors"
          >
            Login
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-gray-100 p-6">
      <div className="max-w-5xl mx-auto">
        <div className="bg-white rounded-lg shadow-md p-6 mb-6">
          <div className="flex justify-between items-center mb-4">
            <h1 className="text-2xl font-bold">BionicPRO Reports</h1>
            <div className="flex items-center gap-4">
              <span className="text-gray-600">
                {user.preferred_username || user.name}
              </span>
              <button
                onClick={handleLogout}
                className="px-3 py-1 text-sm text-gray-600 border border-gray-300 rounded hover:bg-gray-100 transition-colors"
              >
                Logout
              </button>
            </div>
          </div>

          <div className="flex gap-3">
            <button
              onClick={fetchReport}
              disabled={loading}
              className={`px-5 py-2 bg-blue-500 text-white rounded hover:bg-blue-600 transition-colors ${
                loading ? 'opacity-50 cursor-not-allowed' : ''
              }`}
            >
              {loading ? 'Loading...' : 'Get My Report'}
            </button>

            {report && report.cdn_url && (
              <a
                href={report.cdn_url}
                target="_blank"
                rel="noopener noreferrer"
                className="px-5 py-2 bg-green-500 text-white rounded hover:bg-green-600 transition-colors inline-flex items-center"
              >
                Download from CDN
              </a>
            )}

            {report && !report.cached && report.data && report.data.length > 0 && (
              <button
                onClick={downloadReport}
                className="px-5 py-2 bg-gray-500 text-white rounded hover:bg-gray-600 transition-colors"
              >
                Download JSON
              </button>
            )}
          </div>
        </div>

        {error && (
          <div className="bg-red-100 text-red-700 p-4 rounded-lg mb-6">
            {error}
          </div>
        )}

        {report && (
          <div className="bg-white rounded-lg shadow-md p-6">
            <div className="mb-4 text-sm text-gray-500 flex items-center gap-3">
              <span>Period: {report.period.from} — {report.period.to}</span>
              <span>|</span>
              <span>Last ETL: {report.last_etl_date}</span>
              {report.records !== undefined && (
                <>
                  <span>|</span>
                  <span>Records: {report.records}</span>
                </>
              )}
              {report.cached && (
                <span className="bg-green-100 text-green-700 px-2 py-0.5 rounded text-xs font-medium">
                  Cached (CDN)
                </span>
              )}
            </div>

            {report.message && (
              <div className="bg-yellow-50 text-yellow-700 p-3 rounded mb-4">
                {report.message}
              </div>
            )}

            {report.cached && report.cdn_url && (
              <div className="bg-blue-50 p-4 rounded mb-4">
                <p className="text-blue-800 mb-2">
                  Your report is cached and available via CDN for fast access.
                </p>
                <a
                  href={report.cdn_url}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-blue-600 underline hover:text-blue-800 break-all"
                >
                  {report.cdn_url}
                </a>
              </div>
            )}

            {report.data && report.data.length > 0 ? (
              <div className="overflow-x-auto">
                <table className="w-full text-sm border-collapse">
                  <thead>
                    <tr className="bg-gray-50 border-b">
                      <th className="text-left p-3">Date</th>
                      <th className="text-right p-3">Steps</th>
                      <th className="text-right p-3">Avg Battery</th>
                      <th className="text-right p-3">Min Battery</th>
                      <th className="text-right p-3">Signal</th>
                      <th className="text-right p-3">Errors</th>
                      <th className="text-right p-3">Wear (h)</th>
                      <th className="text-right p-3">Readings</th>
                    </tr>
                  </thead>
                  <tbody>
                    {report.data.map((row, idx) => (
                      <tr key={idx} className="border-b hover:bg-gray-50">
                        <td className="p-3">{row.reportDate}</td>
                        <td className="text-right p-3">{row.totalSteps?.toLocaleString()}</td>
                        <td className="text-right p-3">{row.avgBatteryLevel?.toFixed(1)}%</td>
                        <td className="text-right p-3">{row.minBatteryLevel?.toFixed(1)}%</td>
                        <td className="text-right p-3">{row.avgSignalStrength?.toFixed(1)}</td>
                        <td className="text-right p-3">
                          <span className={row.errorCount > 0 ? 'text-red-600 font-medium' : ''}>
                            {row.errorCount}
                          </span>
                        </td>
                        <td className="text-right p-3">{row.totalWearHours?.toFixed(1)}</td>
                        <td className="text-right p-3">{row.recordsCount}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : !report.cached ? (
              <p className="text-gray-500">No report data available for this period.</p>
            ) : null}
          </div>
        )}
      </div>
    </div>
  );
};

export default ReportPage;
