import React, { useEffect, useRef } from 'react';
import QRCode from 'qrcode';

interface QRCodeDisplayProps {
  upiId: string;
  payeeName: string;
  amount: number;
  size?: number;
}

export const QRCodeDisplay: React.FC<QRCodeDisplayProps> = ({
  upiId,
  payeeName,
  amount,
  size = 200,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    if (!canvasRef.current) return;

    // Standard NPCI UPI URI string
    const encodedName = encodeURIComponent(payeeName);
    const upiUri = `upi://pay?pa=${upiId}&pn=${encodedName}&am=${amount}&cu=INR&tn=PaymentTo${encodedName}`;

    QRCode.toCanvas(
      canvasRef.current,
      upiUri,
      {
        width: size,
        margin: 1,
        color: {
          dark: '#000f1d',
          light: '#ffffff',
        },
        errorCorrectionLevel: 'H',
      },
      (error) => {
        if (error) {
          console.error('QR code generation error:', error);
        }
      }
    );
  }, [upiId, payeeName, amount, size]);

  return (
    <div className="relative flex items-center justify-center p-1 bg-white rounded-lg">
      <canvas ref={canvasRef} className="rounded" />
      {/* Centered UPI Badge Overlay */}
      <div className="absolute inset-0 m-auto w-10 h-10 bg-surface-container-lowest rounded-lg border-2 border-primary-container p-1 shadow-md flex items-center justify-center pointer-events-none">
        <div className="w-full h-full bg-primary-container rounded flex flex-col items-center justify-center">
          <span className="font-headline-sm text-[10px] font-bold text-surface-bright tracking-tighter leading-none">
            UPI
          </span>
          <span className="w-3 h-0.5 bg-secondary-fixed mt-0.5 rounded-full"></span>
        </div>
      </div>
    </div>
  );
};
