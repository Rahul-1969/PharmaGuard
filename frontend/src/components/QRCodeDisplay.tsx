import React from 'react';
import { QRCodeSVG } from 'qrcode.react';

interface QRCodeDisplayProps {
  packageId: string;
}

const QRCodeDisplay: React.FC<QRCodeDisplayProps> = ({ packageId }) => {
  const baseUrl = window.location.origin;
  const deepLink = `${baseUrl}/packages/verify?packageId=${encodeURIComponent(packageId)}`;

  return (
    <div className="flex flex-col items-center justify-center p-4 border rounded shadow-sm bg-white" style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', padding: '1rem', border: '1px solid #ccc', borderRadius: '8px', backgroundColor: '#fff' }}>
      <h3 style={{ marginBottom: '1rem' }}>Package QR Code</h3>
      <QRCodeSVG value={deepLink} size={200} />
      <p style={{ marginTop: '1rem', wordBreak: 'break-all', fontSize: '0.875rem', color: '#666' }}>{deepLink}</p>
    </div>
  );
};

export default QRCodeDisplay;
