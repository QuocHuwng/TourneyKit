interface BracketColumnProps {
  title: string;
  teams: [string, string][];
}

function BracketColumn({ title, teams }: BracketColumnProps) {
  const matches: [string, string][][] = [];
  for (let i = 0; i < teams.length; i += 2) {
    matches.push(teams.slice(i, i + 2));
  }
  return (
    <div className="bracket-col">
      <p className="text-[10px] font-bold uppercase tracking-wider text-slate-500">{title}</p>
      {matches.map((match, idx) => (
        <div className="bracket-match" key={`${title}-${idx}`}>
          {match.map((team, tIdx) => (
            <div
              key={`${title}-${idx}-${tIdx}`}
              className="flex justify-between border-b border-white/[.06] px-3 py-2.5 text-[11px] last:border-0"
            >
              <span className={team[0] === "Chưa xác định" ? "text-slate-500" : "text-slate-200"}>
                {team[0]}
              </span>
              <b className="text-cyan-400">{team[1]}</b>
            </div>
          ))}
        </div>
      ))}
    </div>
  );
}

export function BracketTree() {
  return (
    <div className="overflow-x-auto rounded-2xl border border-white/[.07] bg-[#07171d] p-6">
      <div className="bracket min-w-[720px]">
        <BracketColumn
          title="Tứ kết"
          teams={[
            ["FC Thunder", "2"],
            ["Phoenix FC", "0"],
            ["Golden Stars", "1"],
            ["Red Dragons", "3"],
            ["Sài Gòn United", "2"],
            ["The Warriors", "1"],
            ["Hanoi Bulls", "0"],
            ["Blue Ocean", "2"],
          ]}
        />
        <BracketColumn
          title="Bán kết"
          teams={[
            ["FC Thunder", "—"],
            ["Red Dragons", "—"],
            ["Sài Gòn United", "—"],
            ["Blue Ocean", "—"],
          ]}
        />
        <BracketColumn
          title="Chung kết"
          teams={[
            ["Chưa xác định", "—"],
            ["Chưa xác định", "—"],
          ]}
        />
      </div>
    </div>
  );
}
