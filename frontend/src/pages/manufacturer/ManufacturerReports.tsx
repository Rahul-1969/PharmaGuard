import React, { useEffect, useState } from 'react';
import { getManufacturerReports } from '../../api/client';

export const ManufacturerReports: React.FC = () => {
    const [reports, setReports] = useState<any[]>([]);
    const [loading, setLoading] = useState(true);

    useEffect(() => {
        getManufacturerReports()
            .then(setReports)
            .catch(console.error)
            .finally(() => setLoading(false));
    }, []);

    if (loading) return <div className="p-6">Loading...</div>;

    return (
        <div className="p-6">
            <h1 className="text-2xl font-bold mb-4">Package Complaints</h1>
            
            <table className="min-w-full bg-white border border-gray-200">
                <thead>
                    <tr className="bg-gray-100 border-b">
                        <th className="px-4 py-2 text-left">Report ID</th>
                        <th className="px-4 py-2 text-left">Package ID</th>
                        <th className="px-4 py-2 text-left">Reason</th>
                        <th className="px-4 py-2 text-left">Status</th>
                        <th className="px-4 py-2 text-left">Date</th>
                    </tr>
                </thead>
                <tbody>
                    {reports.map(report => (
                        <tr key={report.id} className="border-b">
                            <td className="px-4 py-2">{report.id}</td>
                            <td className="px-4 py-2">{report.packageId}</td>
                            <td className="px-4 py-2">{report.reason}</td>
                            <td className="px-4 py-2">{report.status}</td>
                            <td className="px-4 py-2">{new Date(report.createdAt).toLocaleString()}</td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
};
