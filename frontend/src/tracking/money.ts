const format = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });

/** Rupees, grouped the Indian way: ₹1,23,456. */
export const rupees = (amount: number) => format.format(amount);
