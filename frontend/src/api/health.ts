import type { CarePlan, ExamItem, VitalCard, VitalPoint } from '@/types/health';

export const profile = {
  nickname: '沈茉',
  age: 41,
  gender: '女',
  height: 162,
  bloodType: 'O',
  constitution: '气虚质兼痰湿',
  allergies: ['花粉', '青霉素'],
  chronic: ['高血压前期（随访中）'],
  updatedAt: '2026-09-28',
};

export const vitalCards: VitalCard[] = [
  {
    type: 'blood_pressure',
    label: '血压',
    value: '132/84',
    unit: 'mmHg',
    delta: '+4 / +1',
    trend: 'up',
    state: 'watch',
    note: '晨起测量，处于正常高值区间',
  },
  {
    type: 'blood_sugar',
    label: '空腹血糖',
    value: '5.9',
    unit: 'mmol/L',
    delta: '-0.2',
    trend: 'down',
    state: 'watch',
    note: '接近上限，建议控制精制碳水',
  },
  {
    type: 'weight',
    label: '体重',
    value: '68.4',
    unit: 'kg',
    delta: '-0.6',
    trend: 'down',
    state: 'normal',
    note: '体脂率 24.1%，肌肉量稳定',
  },
  {
    type: 'sleep',
    label: '睡眠',
    value: '6.7',
    unit: '小时',
    delta: '+0.3',
    trend: 'up',
    state: 'watch',
    note: '深睡占比 17%，入睡偏慢',
  },
  {
    type: 'heart_rate',
    label: '静息心率',
    value: '72',
    unit: '次/分',
    delta: '持平',
    trend: 'flat',
    state: 'normal',
    note: '手表近 7 日均值',
  },
];

export const bloodPressureSeries: VitalPoint[] = [
  { day: '09-25', systolic: 128, diastolic: 82 },
  { day: '09-26', systolic: 134, diastolic: 86 },
  { day: '09-27', systolic: 130, diastolic: 83 },
  { day: '09-28', systolic: 136, diastolic: 88 },
  { day: '09-29', systolic: 129, diastolic: 81 },
  { day: '09-30', systolic: 133, diastolic: 85 },
  { day: '10-01', systolic: 127, diastolic: 80 },
  { day: '10-02', systolic: 131, diastolic: 84 },
  { day: '10-03', systolic: 138, diastolic: 89 },
  { day: '10-04', systolic: 132, diastolic: 84 },
  { day: '10-05', systolic: 126, diastolic: 79 },
  { day: '10-06', systolic: 134, diastolic: 86 },
  { day: '10-07', systolic: 130, diastolic: 82 },
  { day: '10-08', systolic: 132, diastolic: 84 },
];

export const weightSeries = [
  69.2, 69.1, 68.9, 69.0, 68.7, 68.8, 68.5, 68.6, 68.3, 68.4, 68.2, 68.5, 68.4, 68.4,
];

export const sleepSeries = [
  6.2, 5.9, 6.8, 7.1, 6.4, 6.0, 7.4, 6.9, 6.5, 6.7, 7.2, 6.3, 6.8, 6.7,
];

export const examItems: ExamItem[] = [
  {
    name: '低密度脂蛋白胆固醇',
    short: 'LDL-C',
    value: '3.62',
    unit: 'mmol/L',
    reference: '< 3.37',
    flag: 'high',
    western: '血脂异常，建议复查并控制饱和脂肪摄入',
    tcm: '多见痰湿内蕴，宜健脾化浊',
  },
  {
    name: '尿酸',
    short: 'UA',
    value: '428',
    unit: 'μmol/L',
    reference: '155 - 357',
    flag: 'high',
    western: '偏高，注意高嘌呤饮食与饮水量',
    tcm: '湿浊下注倾向，忌久坐',
  },
  {
    name: '甘油三酯',
    short: 'TG',
    value: '1.94',
    unit: 'mmol/L',
    reference: '< 1.70',
    flag: 'high',
    western: '轻度升高，与精制糖和饮酒相关',
    tcm: '脾胃运化偏弱，食后易困',
  },
  {
    name: '高密度脂蛋白胆固醇',
    short: 'HDL-C',
    value: '1.08',
    unit: 'mmol/L',
    reference: '> 1.29',
    flag: 'low',
    western: '偏低，规律的有氧运动可改善',
    tcm: '气虚推动无力，宜缓动久行',
  },
  {
    name: '血红蛋白',
    short: 'HGB',
    value: '132',
    unit: 'g/L',
    reference: '115 - 150',
    flag: 'normal',
    western: '正常范围',
    tcm: '气血化源尚可',
  },
  {
    name: '空腹血糖',
    short: 'GLU',
    value: '5.9',
    unit: 'mmol/L',
    reference: '3.9 - 6.1',
    flag: 'normal',
    western: '正常高值，建议年度随访',
    tcm: '脾虚生湿之渐，控甜少夜宵',
  },
];

export const carePlan: CarePlan = {
  constitution: '气虚质',
  syndrome: '气虚质兼痰湿',
  updatedAt: '2026-10-06',
  groups: [
    {
      title: '饮食',
      icon: 'bowl-food',
      items: [
        '早餐加黄芪 10g 与大枣 3 枚煮水代茶',
        '晚餐主食减三分之一，以小米、山药替代精米',
        '忌生冷甜饮，冰饮每周不超过 1 次',
      ],
    },
    {
      title: '运动',
      icon: 'person-simple-walk',
      items: ['八段锦每日 1 套，约 18 分钟', '快走 35 分钟，每周 4 次，心率控制在 110 上下'],
    },
    {
      title: '穴位',
      icon: 'target',
      items: ['足三里、气海各按揉 3 分钟', '睡前艾灸关元 10 分钟，连做 5 日停 2 日'],
    },
    {
      title: '作息',
      icon: 'moon',
      items: ['23:00 前入睡，午间小睡 20 分钟', '午后 14 点后不再摄入咖啡因'],
    },
  ],
};

export const reports = [
  {
    id: 'r-2026q3',
    hospital: '市第一人民医院健康管理中心',
    date: '2026-09-18',
    items: 42,
    abnormal: 4,
    summary: '血脂、尿酸轻度异常，其余项目未见明显异常。建议 3 个月后复查血脂四项。',
  },
  {
    id: 'r-2026q1',
    hospital: '同和体检中心',
    date: '2026-03-02',
    items: 38,
    abnormal: 2,
    summary: '甘油三酯临界，体重较上年下降 1.8 kg，血压处于正常高值。',
  },
];
