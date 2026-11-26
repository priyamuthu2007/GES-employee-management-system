import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'

export default function DepartmentChart({ departments, totalEmployees, colors }) {
  return <div className="chart-area">
    <ResponsiveContainer width="100%" height="100%">
      <PieChart>
        <Pie data={departments} dataKey="count" nameKey="department" innerRadius={69} outerRadius={94} paddingAngle={4} stroke="none">
          {departments.map((entry, index) => <Cell key={entry.department} fill={colors[index % colors.length]} />)}
        </Pie>
        <Tooltip formatter={(value) => [`${value} employees`, 'Team']} />
      </PieChart>
    </ResponsiveContainer>
    <div className="chart-center"><strong>{Number(totalEmployees || 0).toLocaleString()}</strong><span>PEOPLE</span></div>
  </div>
}
