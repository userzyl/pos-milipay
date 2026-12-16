const fs=require('fs');
const p='pay-web/apps/mch/src/views/MchProfileView.test.ts';
let t=fs.readFileSync(p,'utf8');
t=t.replace(`    vi.mocked(fetchMchGeneralProfile).mockResolvedValue({
      contact_name: '',
      contact_phone: '',
      address: '',
      business_hours: '',
      remark: ''
    })`, `    vi.mocked(fetchMchGeneralProfile).mockResolvedValue({
      mch_no: 'MCH_001',
      contact_name: '',
      contact_phone: '',
      address: '',
      business_hours: '',
      remark: ''
    })`);
fs.writeFileSync(p,t);
