import React from 'react';
import { BrowserRouter, Routes, Route } from 'react-router-dom';
import ReportPage from './components/ReportPage';
import CallbackPage from './components/CallbackPage';

const App: React.FC = () => {
  return (
    <BrowserRouter>
      <div className="App">
        <Routes>
          <Route path="/callback" element={<CallbackPage />} />
          <Route path="/" element={<ReportPage />} />
        </Routes>
      </div>
    </BrowserRouter>
  );
};

export default App;
