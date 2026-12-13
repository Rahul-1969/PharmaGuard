import React, { useEffect, useRef, useState } from 'react';
import { Html5Qrcode } from 'html5-qrcode';

interface QRScannerProps {
  onScanSuccess: (packageId: string) => void;
  onScanFailure?: (error: string) => void;
}

const QRScanner: React.FC<QRScannerProps> = ({ onScanSuccess, onScanFailure }) => {
  const scannerRef = useRef<Html5Qrcode | null>(null);
  const [isScanning, setIsScanning] = useState(false);

  useEffect(() => {
    scannerRef.current = new Html5Qrcode("reader");
    let isComponentMounted = true;

    const startScanner = async () => {
      try {
        await scannerRef.current?.start(
          { facingMode: "environment" },
          {
            fps: 10,
            qrbox: { width: 250, height: 250 },
          },
          (decodedText) => {
            if (!isComponentMounted) return;
            try {
              const url = new URL(decodedText);
              const packageId = url.searchParams.get("packageId");
              if (packageId) {
                scannerRef.current?.stop().then(() => {
                  if (isComponentMounted) {
                    setIsScanning(false);
                    onScanSuccess(packageId);
                  }
                });
              } else {
                if (onScanFailure) onScanFailure("No packageId found in the scanned QR code.");
              }
            } catch (e) {
              if (onScanFailure) onScanFailure("Invalid QR code format.");
            }
          },
          () => {
            // Ignore normal parse errors while scanning
          }
        );
        if (isComponentMounted) setIsScanning(true);
      } catch (err) {
        if (isComponentMounted) {
          if (onScanFailure) onScanFailure("Camera access failed or not supported.");
          setIsScanning(false);
        }
      }
    };

    startScanner();

    return () => {
      isComponentMounted = false;
      if (scannerRef.current && scannerRef.current.isScanning) {
        scannerRef.current.stop().catch(console.error);
      }
    };
  }, [onScanSuccess, onScanFailure]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center' }}>
      <div id="reader" style={{ width: '100%', maxWidth: '400px', minHeight: '300px' }}></div>
      {!isScanning && <p style={{ marginTop: '1rem', color: '#666' }}>Initializing camera...</p>}
    </div>
  );
};

export default QRScanner;
