import React, { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { getManufacturerPackageDetail } from '../../api/client';

export const ManufacturerPackageDetail: React.FC = () => {
    const { packageId } = useParams<{ packageId: string }>();
    const [detail, setDetail] = useState<any>(null);
    const [error, setError] = useState('');

    useEffect(() => {
        if (packageId) {
            getManufacturerPackageDetail(packageId)
                .then(setDetail)
                .catch(err => setError(err.message));
        }
    }, [packageId]);

    if (error) return <div className="p-6 text-red-500">Error: {error}</div>;
    if (!detail) return <div className="p-6">Loading...</div>;

    return (
        <div className="p-6">
            <Link to="/manufacturer/dashboard" className="text-blue-500 underline mb-4 inline-block">&larr; Back to Dashboard</Link>
            <h1 className="text-2xl font-bold mb-4">Package Details: {detail.packageId}</h1>
            
            <div className="bg-white shadow p-6 rounded border">
                <h2 className="text-xl font-semibold mb-3">Index Data</h2>
                <p><strong>Product ID:</strong> {detail.productId}</p>
                <p><strong>Batch ID:</strong> {detail.batchId}</p>
                <p><strong>Last Known State:</strong> {detail.lastKnownState}</p>
                <p><strong>Created At:</strong> {new Date(detail.createdAt).toLocaleString()}</p>
                
                <h2 className="text-xl font-semibold mt-6 mb-3">Live Fabric State</h2>
                <p><strong>Current State:</strong> {detail.currentState}</p>
                <p><strong>Current Owner:</strong> {detail.currentOwner}</p>

                {detail.anomalyFlag && (
                    <div className="mt-4 p-4 bg-yellow-100 text-yellow-800 rounded border border-yellow-300">
                        <strong>Unusual verification pattern detected:</strong> {detail.anomalyReason || detail.anomalyFlag}
                    </div>
                )}
            </div>
        </div>
    );
};
