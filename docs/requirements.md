1. Problem Summary

PayLink is a digital wallet and bill-payment backend system designed for the Egyptian market.
It enables customers to pay bills using money stored in their digital wallets.
Customers can initiate payments through the PayLink mobile application or through authorized agents
operating from small shops using PayLink app.
the system should make sure done correctly between customers, wallets, and external billers 
The main challenges are not make the payment twice 
managing wallet balances and held funds, handling different biller integration protocols,
dealing with payment failures and timeouts, and reconciling PayLink records against biller settlement files.
PayLink must also support agent commissions,
fraud checks, notifications, and the ability to integrate new billers without modifying existing core modules.
The goal is to make sure payments are processed correctly,
customers' money is safe, and every transaction can be checked when needed.

2. Stakeholders

Customers =>  Register, manage their wallets, check bill amounts, pay bills, view transaction history, and request refunds when applicable.

Agents =>  Work in small shops using PayLink terminals to help customers pay their bills and earn commissions on successful payments.

Billers =>  Companies that provide bills and receive payments, such as ElectroCo, AquaCo, TopUpNet, and NetCo.

Support Employees =>  Help customers with payment problems, search for payments, and check differences between PayLink records and biller records.

Administrators =>  Manage billers, services, fees, payment limits, promotions, and system settings.

Regulators =>  Make sure financial transactions are properly recorded and follow the required rules.

