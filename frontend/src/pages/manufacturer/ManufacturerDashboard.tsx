import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getManufacturerPackages } from '../../api/client';

export const ManufacturerDashboard: React.FC = () => {
    const [packages, setPackages] = useState<any[]>([]);
    const [loading, setLoading] = useState(true);

    useEffect(() => {
        getManufacturerPackages()
            .then(data => setPackages(data))
            .catch(console.error)
            .finally(() => setLoading(false));
    }, []);

    if (loading) return <div>Loading...</div>;

    return (
        <div className="p-6">
            <h1 className="text-2xl font-bold mb-4">Manufacturer Dashboard</h1>
            <div className="flex gap-4 mb-4">
                <Link to="/manufacturer/reports" className="text-blue-500 underline">View Complaints</Link>
                <Link to="/package/create" className="text-blue-500 underline">Create Package</Link>
            </div>
            
            <table className="min-w-full bg-white border border-gray-200">
                <thead>
                    <tr className="bg-gray-100 border-b">
                        <th className="px-4 py-2 text-left">Package ID</th>
                        <th className="px-4 py-2 text-left">Product ID</th>
                        <th className="px-4 py-2 text-left">Batch ID</th>
                        <th className="px-4 py-2 text-left">Last Known State</th>
                        <th className="px-4 py-2 text-left">Created Date</th>
                        <th className="px-4 py-2 text-left">Action</th>
                    </tr>
                </thead>
                <tbody>
                    {packages.map(pkg => (
                        <tr key={pkg.packageId} className="border-b">
                            <td className="px-4 py-2">{pkg.packageId}</td>
                            <td className="px-4 py-2">{pkg.productId}</td>
                            <td className="px-4 py-2">{pkg.batchId}</td>
                            <td className="px-4 py-2">{pkg.lastKnownState}</td>
                            <td className="px-4 py-2">{new Date(pkg.createdAt).toLocaleString()}</td>
                            <td className="px-4 py-2">
                                <Link to={`/manufacturer/packages/${pkg.packageId}`} className="text-blue-600 hover:underline">
                                    Details
                                </Link>
                            </td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
};
