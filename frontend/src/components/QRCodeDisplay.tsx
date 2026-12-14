import React from 'react';
import { QRCodeSVG } from 'qrcode.react';

interface QRCodeDisplayProps {
  packageId: string;
}

const QRCodeDisplay: React.FC<QRCodeDisplayProps> = ({ packageId }) => {
  const baseUrl = window.location.origin;
  const deepLink = `${baseUrl}/packages/verify?packageId=${encodeURIComponent(packageId)}`;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', padding: '1rem', border: '1px solid var(--border-light)', borderRadius: '8px', backgroundColor: '#ffffff', color: '#0f172a' }}>
      <h3 style={{ marginBottom: '1rem', color: '#0f172a' }}>Package QR Code</h3>
      <QRCodeSVG value={deepLink} size={200} />
      <p style={{ marginTop: '1rem', marginBottom: 0, wordBreak: 'break-all', fontSize: '0.875rem', color: '#475569' }}>{deepLink}</p>
    </div>
  );
};

export default QRCodeDisplay;
